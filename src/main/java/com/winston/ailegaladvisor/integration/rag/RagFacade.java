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
        mode = knowledgeRagStore.isEmbeddingReady() ? "embedding+lexical" : "lexical";
        log.info("【学习·Iter-5】RAG 索引就绪 knowledgeChunks={} mode={}",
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
        int candidateK = Math.max(topK * 3, 6);
        List<LawCitation> knowledge = knowledgeRagStore.retrieve(query, candidateK);
        return truncate(takeTopK(knowledge, topK));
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
     */
    public String buildContextBlock(List<LawCitation> citations) {
        if (citations == null || citations.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        sb.append("以下是与用户问题相关的知识库法规参考片段（来自已上传文献，可能不完整）。");
        sb.append("请优先依据这些片段组织回答，并在论述中点明来源标题；若不足以支撑结论请明确说明不确定。\n");
        int i = 1;
        for (LawCitation c : citations) {
            sb.append("\n[").append(i++).append("] ").append(nullToEmpty(c.title()));
            sb.append("\n来源：").append(nullToEmpty(c.source()));
            sb.append("\n内容：").append(nullToEmpty(c.content())).append("\n");
        }
        return sb.toString().trim();
    }

    private List<LawCitation> truncate(List<LawCitation> hits) {
        int max = Math.max(100, ragProperties.getMaxChunkChars());
        List<LawCitation> result = new ArrayList<>(hits.size());
        for (LawCitation c : hits) {
            String content = c.content() == null ? "" : c.content();
            if (content.length() > max) {
                content = content.substring(0, max) + "...";
            }
            result.add(new LawCitation(c.id(), c.title(), c.source(), content, c.score()));
        }
        return List.copyOf(result);
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
