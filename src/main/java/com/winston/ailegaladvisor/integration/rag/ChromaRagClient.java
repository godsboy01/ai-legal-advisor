package com.winston.ailegaladvisor.integration.rag;

import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 本地 BGE + Chroma Python 服务客户端。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ChromaRagClient {

    private final RagProperties ragProperties;

    private RestClient client() {
        String base = ragProperties.getChromaBaseUrl();
        if (!StringUtils.hasText(base)) {
            base = "http://127.0.0.1:8001";
        }
        return RestClient.builder().baseUrl(base.trim().replaceAll("/+$", "")).build();
    }

    public boolean healthOk() {
        try {
            HealthResponse body = client().get()
                    .uri("/health")
                    .retrieve()
                    .body(HealthResponse.class);
            return body != null && body.isOk();
        } catch (Exception ex) {
            log.warn("Chroma RAG 健康检查失败: {}", ex.getMessage());
            return false;
        }
    }

    public void upsert(List<UpsertItem> items) {
        if (items == null || items.isEmpty()) {
            return;
        }
        UpsertRequest req = new UpsertRequest();
        req.setItems(items);
        client().post()
                .uri("/rag/upsert")
                .contentType(MediaType.APPLICATION_JSON)
                .body(req)
                .retrieve()
                .toBodilessEntity();
    }

    public Map<Long, Double> query(String query, int topK) {
        Map<Long, Double> scores = new HashMap<>();
        if (!StringUtils.hasText(query) || topK <= 0) {
            return scores;
        }
        QueryRequest req = new QueryRequest();
        req.setQuery(query);
        req.setTopK(topK);
        QueryResponse body = client().post()
                .uri("/rag/query")
                .contentType(MediaType.APPLICATION_JSON)
                .body(req)
                .retrieve()
                .body(QueryResponse.class);
        if (body == null || body.getHits() == null) {
            return scores;
        }
        for (Hit hit : body.getHits()) {
            if (hit == null || !StringUtils.hasText(hit.getId())) {
                continue;
            }
            try {
                Long id = Long.parseLong(hit.getId().trim());
                if (hit.getScore() > 0) {
                    scores.put(id, hit.getScore());
                }
            } catch (NumberFormatException ignored) {
                // skip non-numeric probe ids like probe-lease-703
            }
        }
        return scores;
    }

    public void deleteByDocumentId(Long documentId) {
        if (documentId == null) {
            return;
        }
        DeleteRequest req = new DeleteRequest();
        req.setDocumentId(String.valueOf(documentId));
        client().post()
                .uri("/rag/delete")
                .contentType(MediaType.APPLICATION_JSON)
                .body(req)
                .retrieve()
                .toBodilessEntity();
    }

    public void deleteByIds(List<String> ids) {
        if (ids == null || ids.isEmpty()) {
            return;
        }
        DeleteRequest req = new DeleteRequest();
        req.setIds(ids);
        client().post()
                .uri("/rag/delete")
                .contentType(MediaType.APPLICATION_JSON)
                .body(req)
                .retrieve()
                .toBodilessEntity();
    }

    @Data
    public static class HealthResponse {
        private boolean ok;
        private String model;
        private String collection;
        private int count;
    }

    @Data
    public static class UpsertItem {
        private String id;
        private String document;
        private String documentId;
        private String title;
        private String articleNo;
        private String chapterPath;
        private String chunkKind;
        private String category;
    }

    @Data
    public static class UpsertRequest {
        private List<UpsertItem> items = new ArrayList<>();
    }

    @Data
    public static class QueryRequest {
        private String query;
        private int topK = 8;
    }

    @Data
    public static class QueryResponse {
        private List<Hit> hits = new ArrayList<>();
    }

    @Data
    public static class Hit {
        private String id;
        private double score;
        private double distance;
    }

    @Data
    public static class DeleteRequest {
        private List<String> ids;
        private String documentId;
    }
}
