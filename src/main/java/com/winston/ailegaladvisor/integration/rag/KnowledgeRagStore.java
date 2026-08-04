package com.winston.ailegaladvisor.integration.rag;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.winston.ailegaladvisor.integration.llm.LlmModelConfig;
import com.winston.ailegaladvisor.integration.llm.LlmProperties;
import com.winston.ailegaladvisor.modules.knowledge.entity.LawChunkRecord;
import com.winston.ailegaladvisor.modules.knowledge.mapper.LawChunkMapper;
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
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 用户上传法律文献的动态知识索引（DB 切片 + 内存检索）。
 * <p>
 * 【学习】切片真相在 MySQL law_chunk；进程内维护关键词/向量索引供对话引用。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class KnowledgeRagStore implements LawRetriever {

    private final LawChunkMapper lawChunkMapper;
    private final LlmProperties llmProperties;
    private final RagProperties ragProperties;

    /** chunkId → 切片 */
    private final Map<Long, LawChunkRecord> chunkMap = new ConcurrentHashMap<>();
    private InMemoryEmbeddingStore<TextSegment> embeddingStore;
    private EmbeddingModel embeddingModel;
    private boolean embeddingReady;

    @PostConstruct
    void init() {
        reloadFromDatabase();
    }

    public synchronized void reloadFromDatabase() {
        chunkMap.clear();
        embeddingStore = new InMemoryEmbeddingStore<>();
        embeddingReady = false;
        List<LawChunkRecord> rows;
        try {
            rows = lawChunkMapper.selectList(new LambdaQueryWrapper<LawChunkRecord>()
                    .eq(LawChunkRecord::getStatus, "ACTIVE")
                    .orderByAsc(LawChunkRecord::getId));
        } catch (Exception ex) {
            log.warn("【学习】知识库表未就绪，跳过索引加载（请执行 schema_v6_law_knowledge.sql）: {}",
                    ex.getMessage());
            return;
        }
        for (LawChunkRecord row : rows) {
            chunkMap.put(row.getId(), row);
        }
        initEmbeddingModel();
        if (embeddingReady) {
            for (LawChunkRecord row : rows) {
                addEmbedding(row);
            }
        }
        log.info("【学习】知识库索引已加载 chunks={} embedding={}", chunkMap.size(), embeddingReady);
    }

    public synchronized void upsertChunks(List<LawChunkRecord> rows) {
        if (rows == null || rows.isEmpty()) {
            return;
        }
        for (LawChunkRecord row : rows) {
            chunkMap.put(row.getId(), row);
            if (embeddingReady) {
                addEmbedding(row);
            }
        }
    }

    public synchronized void removeByDocumentId(Long documentId) {
        if (documentId == null) {
            return;
        }
        chunkMap.entrySet().removeIf(e -> documentId.equals(e.getValue().getDocumentId()));
        rebuildEmbeddingFromMap();
    }

    private void rebuildEmbeddingFromMap() {
        embeddingStore = new InMemoryEmbeddingStore<>();
        if (!embeddingReady) {
            return;
        }
        for (LawChunkRecord row : chunkMap.values()) {
            addEmbedding(row);
        }
    }

    public int size() {
        return chunkMap.size();
    }

    public boolean isEmbeddingReady() {
        return embeddingReady;
    }

    @Override
    public List<LawCitation> retrieve(String query, int topK) {
        if (!StringUtils.hasText(query) || topK <= 0 || chunkMap.isEmpty()) {
            return List.of();
        }
        if (embeddingReady) {
            List<LawCitation> vectorHits = retrieveByEmbedding(query, topK);
            if (!vectorHits.isEmpty()) {
                return vectorHits;
            }
        }
        return retrieveByLexical(query, topK);
    }

    private List<LawCitation> retrieveByEmbedding(String query, int topK) {
        try {
            Embedding q = embeddingModel.embed(query).content();
            EmbeddingSearchResult<TextSegment> result = embeddingStore.search(EmbeddingSearchRequest.builder()
                    .queryEmbedding(q)
                    .maxResults(topK)
                    .build());
            List<LawCitation> citations = new ArrayList<>();
            for (EmbeddingMatch<TextSegment> match : result.matches()) {
                TextSegment segment = match.embedded();
                if (segment == null || segment.metadata() == null) {
                    continue;
                }
                String id = segment.metadata().getString("id");
                Long chunkId = parseLong(id);
                LawChunkRecord row = chunkId == null ? null : chunkMap.get(chunkId);
                if (row == null) {
                    citations.add(new LawCitation(
                            id,
                            segment.metadata().getString("title"),
                            segment.metadata().getString("source"),
                            segment.text(),
                            match.score() == null ? 0D : match.score().doubleValue()));
                } else {
                    citations.add(toCitation(row, match.score() == null ? 0D : match.score().doubleValue()));
                }
            }
            return List.copyOf(citations);
        } catch (Exception ex) {
            log.warn("知识库向量检索失败，降级关键词: {}", ex.getMessage());
            return List.of();
        }
    }

    private List<LawCitation> retrieveByLexical(String query, int topK) {
        Set<String> tokens = LexicalScorer.tokenize(query);
        if (tokens.isEmpty()) {
            return List.of();
        }
        List<LawCitation> scored = new ArrayList<>();
        for (LawChunkRecord row : chunkMap.values()) {
            double score = LexicalScorer.score(row.getTitle(), row.getContent(), tokens, query);
            if (score > 0) {
                scored.add(toCitation(row, score));
            }
        }
        scored.sort(Comparator.comparingDouble(LawCitation::score).reversed());
        if (scored.isEmpty()) {
            return List.of();
        }
        double max = scored.get(0).score();
        List<LawCitation> filtered = scored.stream()
                .filter(c -> LexicalScorer.passRelativeThreshold(c.score(), max))
                .toList();
        if (filtered.size() > topK) {
            return List.copyOf(filtered.subList(0, topK));
        }
        return List.copyOf(filtered);
    }

    private void initEmbeddingModel() {
        if (!ragProperties.isEmbeddingEnabled()) {
            embeddingReady = false;
            log.info("知识库向量已关闭 app.rag.embedding-enabled=false，使用关键词检索");
            return;
        }
        if (!llmProperties.hasApiKey()) {
            embeddingReady = false;
            return;
        }
        try {
            embeddingModel = OpenAiEmbeddingModel.builder()
                    .apiKey(llmProperties.getApiKey())
                    .baseUrl(LlmModelConfig.normalizeBaseUrl(llmProperties.getBaseUrl()))
                    .modelName(ragProperties.getEmbeddingModel())
                    .timeout(Duration.ofSeconds(60))
                    .build();
            // 【学习】仅 builder 成功不够：DeepSeek 等厂商常无 embedding，必须探测一次
            embeddingModel.embed("probe").content();
            embeddingReady = true;
            log.info("知识库向量模型可用 model={}", ragProperties.getEmbeddingModel());
        } catch (Exception ex) {
            embeddingReady = false;
            embeddingModel = null;
            log.warn("知识库向量不可用（将仅用关键词检索，不影响入库与对话引用）: {} - {}",
                    ex.getClass().getSimpleName(),
                    StringUtils.hasText(ex.getMessage()) ? ex.getMessage() : "无错误信息");
        }
    }

    private void addEmbedding(LawChunkRecord row) {
        if (!embeddingReady || embeddingModel == null) {
            return;
        }
        try {
            Metadata metadata = new Metadata();
            metadata.put("id", String.valueOf(row.getId()));
            metadata.put("title", nullToEmpty(row.getTitle()));
            metadata.put("source", nullToEmpty(row.getSource()));
            metadata.put("documentId", String.valueOf(row.getDocumentId()));
            TextSegment segment = TextSegment.from(nullToEmpty(row.getContent()), metadata);
            Embedding embedding = embeddingModel.embed(segment).content();
            embeddingStore.add(embedding, segment);
        } catch (Exception ex) {
            // 运行期失败：关闭向量，后续切片不再打点，避免刷屏
            embeddingReady = false;
            log.warn("知识库向量化失败，已降级关键词检索 chunkId={} cause={} - {}",
                    row.getId(),
                    ex.getClass().getSimpleName(),
                    StringUtils.hasText(ex.getMessage()) ? ex.getMessage() : "无错误信息");
        }
    }

    private static LawCitation toCitation(LawChunkRecord row, double score) {
        return new LawCitation(
                "doc-" + row.getDocumentId() + "#" + row.getChunkIndex(),
                row.getTitle(),
                row.getSource(),
                row.getContent(),
                score);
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
