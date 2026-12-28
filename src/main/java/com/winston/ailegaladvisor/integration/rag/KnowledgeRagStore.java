package com.winston.ailegaladvisor.integration.rag;

import com.winston.ailegaladvisor.integration.llm.LlmModelConfig;
import com.winston.ailegaladvisor.integration.llm.LlmProperties;
import dev.langchain4j.data.document.Metadata;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.model.openai.OpenAiEmbeddingModel;
import dev.langchain4j.store.embedding.EmbeddingMatch;
import dev.langchain4j.store.embedding.EmbeddingSearchRequest;
import dev.langchain4j.store.embedding.EmbeddingSearchResult;
import dev.langchain4j.store.embedding.inmemory.InMemoryEmbeddingStore;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 用户上传法律文献的动态知识索引（DB 切片 + lexical / Chroma hybrid）。
 * <p>
 * 【学习】vector-store=chroma 时走本地 BGE+Chroma HTTP；memory 时走进程内 OpenAI 兼容 Embedding。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class KnowledgeRagStore implements LawRetriever {

    private final LawChunkSource lawChunkSource;
    private final LlmProperties llmProperties;
    private final RagProperties ragProperties;
    private final ChromaRagClient chromaRagClient;

    /** chunkId → 切片 */
    private final Map<Long, LawChunkSnapshot> chunkMap = new ConcurrentHashMap<>();
    private InMemoryEmbeddingStore<TextSegment> embeddingStore;
    private EmbeddingModel embeddingModel;
    private boolean embeddingReady;
    private String vectorBackend = "none";

    @PostConstruct
    void init() {
        reloadFromDatabase();
    }

    public synchronized void reloadFromDatabase() {
        chunkMap.clear();
        embeddingStore = new InMemoryEmbeddingStore<>();
        embeddingReady = false;
        vectorBackend = "none";
        List<LawChunkSnapshot> rows;
        try {
            rows = lawChunkSource.loadActive();
        } catch (Exception ex) {
            log.warn("【学习】知识库表未就绪，跳过索引加载: {}", ex.getMessage());
            return;
        }
        for (LawChunkSnapshot row : rows) {
            chunkMap.put(row.getId(), row);
        }
        initVectorBackend();
        if (embeddingReady && ragProperties.useMemoryEmbedding()) {
            for (LawChunkSnapshot row : rows) {
                addMemoryEmbedding(row);
            }
        }
        if (embeddingReady && ragProperties.useChroma() && !rows.isEmpty()) {
            syncChromaOnStartup(rows);
        }
        log.info("【学习】知识库索引已加载 chunks={} embedding={} backend={}",
                chunkMap.size(), embeddingReady, vectorBackend);
    }

    /**
     * 启动时若 Chroma 条数已与 MySQL ACTIVE 切片一致，跳过全量 upsert，缩短启动。
     * 条数不一致时仍全量同步，避免漏向量。
     */
    static boolean skipStartupUpsert(Integer chromaCount, int dbCount) {
        return chromaCount != null && dbCount > 0 && chromaCount == dbCount;
    }

    private void syncChromaOnStartup(List<LawChunkSnapshot> rows) {
        ChromaRagClient.HealthResponse health = chromaRagClient.health();
        Integer chromaCount = health == null ? null : health.getCount();
        if (skipStartupUpsert(chromaCount, rows.size())) {
            log.info("Chroma 切片数已对齐 count={}，跳过启动全量 upsert", chromaCount);
            return;
        }
        try {
            chromaRagClient.upsert(toUpsertItems(rows));
            log.info("已向 Chroma 同步存量切片 count={} chromaCount={}", rows.size(), chromaCount);
        } catch (Exception ex) {
            log.warn("Chroma 存量同步失败（检索仍可降级关键词）: {}", ex.getMessage());
        }
    }

    public synchronized void upsertChunks(List<LawChunkSnapshot> rows) {
        if (rows == null || rows.isEmpty()) {
            return;
        }
        for (LawChunkSnapshot row : rows) {
            chunkMap.put(row.getId(), row);
            if (embeddingReady && ragProperties.useMemoryEmbedding()) {
                addMemoryEmbedding(row);
            }
        }
        if (embeddingReady && ragProperties.useChroma()) {
            try {
                chromaRagClient.upsert(toUpsertItems(rows));
            } catch (Exception ex) {
                log.warn("Chroma upsert 失败: {}", ex.getMessage());
            }
        }
    }

    public synchronized void removeByDocumentId(Long documentId) {
        if (documentId == null) {
            return;
        }
        chunkMap.entrySet().removeIf(e -> documentId.equals(e.getValue().getDocumentId()));
        if (ragProperties.useChroma() && embeddingReady) {
            try {
                chromaRagClient.deleteByDocumentId(documentId);
            } catch (Exception ex) {
                log.warn("Chroma delete 失败 documentId={}: {}", documentId, ex.getMessage());
            }
        }
        if (ragProperties.useMemoryEmbedding()) {
            rebuildMemoryEmbeddingFromMap();
        }
    }

    private void rebuildMemoryEmbeddingFromMap() {
        embeddingStore = new InMemoryEmbeddingStore<>();
        if (!embeddingReady || !ragProperties.useMemoryEmbedding()) {
            return;
        }
        for (LawChunkSnapshot row : chunkMap.values()) {
            addMemoryEmbedding(row);
        }
    }

    public int size() {
        return chunkMap.size();
    }

    public boolean isEmbeddingReady() {
        return embeddingReady;
    }

    public String vectorBackend() {
        return vectorBackend;
    }

    @Override
    public List<LawCitation> retrieve(String query, int topK) {
        if (!StringUtils.hasText(query) || topK <= 0 || chunkMap.isEmpty()) {
            return List.of();
        }
        Map<Long, Double> lexicalScores = scoreLexical(query);
        injectRareDistinctiveHits(query, lexicalScores);
        if (!embeddingReady) {
            return takeTopFromRaw(lexicalScores, topK, false);
        }
        Map<Long, Double> vectorScores = scoreEmbedding(query, Math.max(topK * 4, 12));
        if (vectorScores.isEmpty()) {
            return takeTopFromRaw(lexicalScores, topK, false);
        }
        return takeTopFromHybrid(query, lexicalScores, vectorScores, topK);
    }

    private Map<Long, Double> scoreLexical(String query) {
        Set<String> tokens = LexicalScorer.tokenize(query);
        Map<Long, Double> scores = new HashMap<>();
        if (tokens.isEmpty() && !StringUtils.hasText(query)) {
            return scores;
        }
        for (LawChunkSnapshot row : chunkMap.values()) {
            double score = LexicalScorer.score(row.getTitle(), row.getContent(), tokens, query);
            score += LexicalScorer.articleBonus(query, row.getArticleNo());
            if (score > 0) {
                scores.put(row.getId(), score);
            }
        }
        return scores;
    }

    private Map<Long, Double> scoreEmbedding(String query, int maxResults) {
        if (ragProperties.useChroma()) {
            try {
                Map<Long, Double> raw = chromaRagClient.query(query, maxResults);
                Map<Long, Double> filtered = new HashMap<>();
                for (Map.Entry<Long, Double> e : raw.entrySet()) {
                    if (chunkMap.containsKey(e.getKey())) {
                        filtered.put(e.getKey(), e.getValue());
                    }
                }
                return filtered;
            } catch (Exception ex) {
                log.warn("Chroma 向量检索失败，降级关键词: {}", ex.getMessage());
                return Map.of();
            }
        }
        return scoreMemoryEmbedding(query, maxResults);
    }

    private Map<Long, Double> scoreMemoryEmbedding(String query, int maxResults) {
        Map<Long, Double> scores = new HashMap<>();
        try {
            Embedding q = embeddingModel.embed(query).content();
            EmbeddingSearchResult<TextSegment> result = embeddingStore.search(EmbeddingSearchRequest.builder()
                    .queryEmbedding(q)
                    .maxResults(maxResults)
                    .build());
            for (EmbeddingMatch<TextSegment> match : result.matches()) {
                TextSegment segment = match.embedded();
                if (segment == null || segment.metadata() == null) {
                    continue;
                }
                Long chunkId = parseLong(segment.metadata().getString("id"));
                if (chunkId == null || !chunkMap.containsKey(chunkId)) {
                    continue;
                }
                double score = match.score() == null ? 0D : match.score().doubleValue();
                if (score > 0) {
                    scores.put(chunkId, score);
                }
            }
        } catch (Exception ex) {
            log.warn("知识库向量检索失败，降级关键词: {}", ex.getMessage());
        }
        return scores;
    }

    private List<LawCitation> takeTopFromHybrid(
            String query,
            Map<Long, Double> lexicalScores,
            Map<Long, Double> vectorScores,
            int topK) {
        double lexMax = maxValue(lexicalScores);
        double vecMax = maxValue(vectorScores);
        double alpha = clampWeight(ragProperties.getHybridVectorWeight());
        double beta = clampWeight(ragProperties.getHybridLexicalWeight());
        double sum = alpha + beta;
        if (sum <= 0) {
            alpha = 0.65;
            beta = 0.35;
            sum = 1.0;
        }
        alpha /= sum;
        beta /= sum;

        Map<Long, Double> merged = new HashMap<>();
        for (Long id : unionKeys(lexicalScores, vectorScores)) {
            // 【学习】向量分和词面分量纲不同，先各自除以本轮最大值再加权
            double lexNorm = lexMax > 0 ? lexicalScores.getOrDefault(id, 0D) / lexMax : 0D;
            double vecNorm = vecMax > 0 ? vectorScores.getOrDefault(id, 0D) / vecMax : 0D;
            double finalScore = alpha * vecNorm + beta * lexNorm;
            if (finalScore > 0) {
                merged.put(id, finalScore);
            }
        }
        injectRareDistinctiveHits(query, merged);
        return takeTopFromRaw(merged, topK, false);
    }

    /**
     * 把问句里较稀有的区分词命中补进候选池，避免向量只召回相邻法条。
     * 出现次数过多的词（如「到期」）不加，防止噪声灌入。
     */
    private void injectRareDistinctiveHits(String query, Map<Long, Double> scores) {
        Set<String> distinctive = LexicalScorer.distinctiveTokens(query);
        if (distinctive.isEmpty() || chunkMap.isEmpty()) {
            return;
        }
        double max = maxValue(scores);
        double floor = max > 0 ? Math.max(max * 0.72, 0.35) : 0.55;
        int rareCap = Math.max(6, chunkMap.size() / 40);
        for (String token : distinctive) {
            if (token.startsWith("不") || token.startsWith("未") || token.startsWith("没")) {
                continue;
            }
            List<Long> hits = new ArrayList<>();
            for (LawChunkSnapshot row : chunkMap.values()) {
                String hay = (nullToEmpty(row.getTitle()) + " " + nullToEmpty(row.getContent()))
                        .toLowerCase(Locale.ROOT);
                if (hay.contains(token)) {
                    hits.add(row.getId());
                }
            }
            if (hits.isEmpty() || hits.size() > rareCap) {
                continue;
            }
            for (Long id : hits) {
                scores.merge(id, floor, Math::max);
            }
        }
    }

    private List<LawCitation> takeTopFromRaw(Map<Long, Double> scores, int topK, boolean applyThreshold) {
        if (scores.isEmpty()) {
            return List.of();
        }
        List<Map.Entry<Long, Double>> ranked = new ArrayList<>(scores.entrySet());
        ranked.sort(Map.Entry.<Long, Double>comparingByValue().reversed());
        double max = ranked.get(0).getValue();
        List<LawCitation> citations = new ArrayList<>();
        for (Map.Entry<Long, Double> entry : ranked) {
            if (applyThreshold && !LexicalScorer.passRelativeThreshold(entry.getValue(), max)) {
                continue;
            }
            LawChunkSnapshot row = chunkMap.get(entry.getKey());
            if (row == null) {
                continue;
            }
            citations.add(toCitation(row, entry.getValue()));
            if (citations.size() >= topK) {
                break;
            }
        }
        return List.copyOf(citations);
    }

    private void initVectorBackend() {
        if (!ragProperties.isEmbeddingEnabled()) {
            embeddingReady = false;
            vectorBackend = "none";
            log.info("知识库向量已关闭 app.rag.embedding-enabled=false，使用关键词检索");
            return;
        }
        if (ragProperties.useChroma()) {
            if (chromaRagClient.healthOk()) {
                embeddingReady = true;
                vectorBackend = "chroma";
                log.info("知识库向量后端=chroma baseUrl={}", ragProperties.getChromaBaseUrl());
            } else {
                embeddingReady = false;
                vectorBackend = "none";
                log.warn("Chroma RAG 不可用（请先启动 notebooks/rag_service），降级关键词检索");
            }
            return;
        }
        if (ragProperties.useMemoryEmbedding()) {
            initMemoryEmbeddingModel();
            return;
        }
        embeddingReady = false;
        vectorBackend = "none";
        log.info("vector-store={}，不启用向量检索", ragProperties.getVectorStore());
    }

    private void initMemoryEmbeddingModel() {
        String apiKey = resolveEmbeddingApiKey();
        String baseUrl = resolveEmbeddingBaseUrl();
        if (!StringUtils.hasText(apiKey)) {
            embeddingReady = false;
            vectorBackend = "none";
            log.info("memory 模式未配置 API Key，使用关键词检索");
            return;
        }
        try {
            embeddingModel = OpenAiEmbeddingModel.builder()
                    .apiKey(apiKey)
                    .baseUrl(LlmModelConfig.normalizeBaseUrl(baseUrl))
                    .modelName(ragProperties.getEmbeddingModel())
                    .timeout(Duration.ofSeconds(60))
                    .build();
            embeddingModel.embed("probe").content();
            embeddingReady = true;
            vectorBackend = "memory";
            log.info("知识库向量后端=memory model={}", ragProperties.getEmbeddingModel());
        } catch (Exception ex) {
            embeddingReady = false;
            embeddingModel = null;
            vectorBackend = "none";
            log.warn("memory Embedding 不可用，降级关键词: {} - {}",
                    ex.getClass().getSimpleName(),
                    StringUtils.hasText(ex.getMessage()) ? ex.getMessage() : "无错误信息");
        }
    }

    private String resolveEmbeddingApiKey() {
        if (StringUtils.hasText(ragProperties.getEmbeddingApiKey())) {
            return ragProperties.getEmbeddingApiKey().trim();
        }
        return llmProperties.getApiKey();
    }

    private String resolveEmbeddingBaseUrl() {
        if (StringUtils.hasText(ragProperties.getEmbeddingBaseUrl())) {
            return ragProperties.getEmbeddingBaseUrl().trim();
        }
        return llmProperties.getBaseUrl();
    }

    private void addMemoryEmbedding(LawChunkSnapshot row) {
        if (!embeddingReady || embeddingModel == null) {
            return;
        }
        try {
            Metadata metadata = new Metadata();
            metadata.put("id", String.valueOf(row.getId()));
            metadata.put("title", nullToEmpty(row.getTitle()));
            metadata.put("source", nullToEmpty(row.getSource()));
            metadata.put("documentId", String.valueOf(row.getDocumentId()));
            if (StringUtils.hasText(row.getArticleNo())) {
                metadata.put("articleNo", row.getArticleNo());
            }
            TextSegment segment = TextSegment.from(buildEmbedText(row), metadata);
            Embedding embedding = embeddingModel.embed(segment).content();
            embeddingStore.add(embedding, segment);
        } catch (Exception ex) {
            embeddingReady = false;
            log.warn("memory 向量化失败，已降级关键词 chunkId={}: {}", row.getId(), ex.getMessage());
        }
    }

    private List<ChromaRagClient.UpsertItem> toUpsertItems(List<LawChunkSnapshot> rows) {
        List<ChromaRagClient.UpsertItem> items = new ArrayList<>(rows.size());
        for (LawChunkSnapshot row : rows) {
            if (row.getId() == null) {
                continue;
            }
            ChromaRagClient.UpsertItem item = new ChromaRagClient.UpsertItem();
            item.setId(String.valueOf(row.getId()));
            item.setDocument(buildEmbedText(row));
            item.setDocumentId(row.getDocumentId() == null ? null : String.valueOf(row.getDocumentId()));
            item.setTitle(row.getTitle());
            item.setArticleNo(row.getArticleNo());
            item.setChapterPath(row.getChapterPath());
            item.setChunkKind(row.getChunkKind());
            items.add(item);
        }
        return items;
    }

    private static String buildEmbedText(LawChunkSnapshot row) {
        StringBuilder sb = new StringBuilder();
        if (StringUtils.hasText(row.getTitle())) {
            sb.append(row.getTitle()).append('\n');
        }
        if (StringUtils.hasText(row.getArticleNo())) {
            sb.append(row.getArticleNo()).append('\n');
        }
        if (StringUtils.hasText(row.getChapterPath())) {
            sb.append(row.getChapterPath()).append('\n');
        }
        sb.append(nullToEmpty(row.getContent()));
        return sb.toString();
    }

    private static LawCitation toCitation(LawChunkSnapshot row, double score) {
        return new LawCitation(
                "doc-" + row.getDocumentId() + "#" + row.getChunkIndex(),
                row.getTitle(),
                row.getSource(),
                row.getContent(),
                score);
    }

    private static double maxValue(Map<Long, Double> scores) {
        return scores.values().stream().mapToDouble(Double::doubleValue).max().orElse(0D);
    }

    private static double clampWeight(double value) {
        if (Double.isNaN(value) || value < 0) {
            return 0D;
        }
        return value;
    }

    private static Set<Long> unionKeys(Map<Long, Double> a, Map<Long, Double> b) {
        Map<Long, Boolean> keys = new HashMap<>();
        for (Long id : a.keySet()) {
            keys.put(id, Boolean.TRUE);
        }
        for (Long id : b.keySet()) {
            keys.put(id, Boolean.TRUE);
        }
        return keys.keySet();
    }

    private static Long parseLong(String value) {
        try {
            return value == null ? null : Long.parseLong(value);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
