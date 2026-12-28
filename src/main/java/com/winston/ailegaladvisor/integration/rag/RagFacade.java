package com.winston.ailegaladvisor.integration.rag;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * RAG 门面：仅检索用户上传知识库切片。
 * <p>
 * 【学习】内置示例语料已移除；无上传文献时对话不注入法规引用。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RagFacade {

    private final RagProperties ragProperties;
    private final KnowledgeRagStore knowledgeRagStore;

    private String mode = "lexical";

    @PostConstruct
    void init() {
        if (!ragProperties.isEnabled()) {
            mode = "disabled";
            log.info("【学习·Iter-5】RAG 已关闭 app.rag.enabled=false");
            return;
        }
        mode = knowledgeRagStore.isEmbeddingReady()
                ? "hybrid/" + knowledgeRagStore.vectorBackend()
                : "lexical";
        log.info("【学习·P1】RAG 索引就绪 knowledgeChunks={} mode={}",
                knowledgeRagStore.size(), mode);
    }

    public boolean isEnabled() {
        return ragProperties.isEnabled();
    }

    public String mode() {
        return mode;
    }

    public List<LawCitation> retrieve(String query) {
        if (!ragProperties.isEnabled() || !StringUtils.hasText(query)) {
            return List.of();
        }
        int topK = Math.max(1, ragProperties.getTopK());
        // 【学习】先多召回再重排截断，给区分词重排留余地，避免过早丢掉含「押金」的切片
        int candidateK = Math.max(topK * 4, 8);
        List<LawCitation> knowledge = knowledgeRagStore.retrieve(query, candidateK);
        // 前端「查看原文」用完整切片；进 Prompt 时在 buildContextBlock 再截断
        return takeTopK(CitationReranker.rerank(query, knowledge, candidateK), topK);
    }

    private List<LawCitation> takeTopK(List<LawCitation> hits, int topK) {
        if (hits == null || hits.isEmpty()) {
            return List.of();
        }
        List<LawCitation> all = new ArrayList<>(hits);
        all.sort(Comparator.comparingDouble(LawCitation::score).reversed());
        double max = all.get(0).score();
        Map<String, LawCitation> merged = new LinkedHashMap<>();
        for (LawCitation c : all) {
            if (!LexicalScorer.passRelativeThreshold(c.score(), max)) {
                continue;
            }
            String key = nullToEmpty(c.id()) + "|" + nullToEmpty(c.title());
            merged.putIfAbsent(key, c);
            if (merged.size() >= topK) {
                break;
            }
        }
        return List.copyOf(merged.values());
    }

    /**
     * 拼进 Prompt 的检索上下文文本。
     * <p>
     * 【学习】强制模型用 [1][2][3] 对应下方参考依据，减少「正文引用」与「气泡下方列表」不一致。
     */
    public String buildContextBlock(List<LawCitation> citations) {
        if (citations == null || citations.isEmpty()) {
            return "";
        }
        int max = Math.max(100, ragProperties.getMaxChunkChars());
        StringBuilder sb = new StringBuilder();
        sb.append("以下是与用户问题相关的知识库法规参考片段（来自已上传文献，可能不完整）。\n");
        sb.append("硬性要求：\n");
        sb.append("1）论述中引用法条时，必须使用下方编号，写作「依据[1]」「参见[2]」等形式；\n");
        sb.append("2）只能依据这些片段作答，不要编造未出现在下列列表中的具体条号或标题；\n");
        sb.append("3）若片段不足以支撑结论，请明确说明不确定，并提示用户补充事实。\n");
        int i = 1;
        for (LawCitation c : citations) {
            String content = c.content() == null ? "" : c.content();
            if (content.length() > max) {
                content = content.substring(0, max) + "...";
            }
            sb.append("\n[").append(i++).append("] ").append(nullToEmpty(c.title()));
            sb.append("\n来源：").append(nullToEmpty(c.source()));
            sb.append("\n内容：").append(content).append("\n");
        }
        return sb.toString().trim();
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
