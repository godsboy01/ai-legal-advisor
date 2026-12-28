package com.winston.ailegaladvisor.integration.rag;

import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.hutool.json.JSONUtil;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 本地 BGE + Chroma Python 服务客户端。
 * <p>
 * 【学习】Spring Boot 4 不自动提供 RestClient.Builder / com.fasterxml ObjectMapper Bean，
 * 此处与 ChatService / OpLog 一致，用 Hutool HttpRequest + JSONUtil。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ChromaRagClient {

    /** 【学习】存量全量 upsert 可能到分钟级，超时放到 5 分钟；单次检索失败由上层降级关键词 */
    private static final int TIMEOUT_MS = 300_000;

    private final RagProperties ragProperties;

    private String baseUrl() {
        String base = ragProperties.getChromaBaseUrl();
        if (!StringUtils.hasText(base)) {
            base = "http://127.0.0.1:8001";
        }
        return base.trim().replaceAll("/+$", "");
    }

    public boolean healthOk() {
        HealthResponse resp = health();
        return resp != null && resp.isOk();
    }

    public HealthResponse health() {
        try {
            String body = HttpRequest.get(baseUrl() + "/health")
                    .timeout(5_000)
                    .execute()
                    .body();
            return JSONUtil.toBean(body, HealthResponse.class);
        } catch (Exception ex) {
            log.warn("Chroma RAG 健康检查失败: {}", ex.getMessage());
            return null;
        }
    }

    public void upsert(List<UpsertItem> items) {
        if (items == null || items.isEmpty()) {
            return;
        }
        UpsertRequest req = new UpsertRequest();
        req.setItems(items);
        try (HttpResponse response = HttpRequest.post(baseUrl() + "/rag/upsert")
                .header("Content-Type", "application/json; charset=UTF-8")
                .body(JSONUtil.toJsonStr(req))
                .timeout(TIMEOUT_MS)
                .execute()) {
            if (!response.isOk()) {
                throw new IllegalStateException("HTTP " + response.getStatus() + ": " + response.body());
            }
        }
    }

    public Map<Long, Double> query(String query, int topK) {
        Map<Long, Double> scores = new HashMap<>();
        if (!StringUtils.hasText(query) || topK <= 0) {
            return scores;
        }
        QueryRequest req = new QueryRequest();
        req.setQuery(query);
        req.setTopK(topK);
        try (HttpResponse response = HttpRequest.post(baseUrl() + "/rag/query")
                .header("Content-Type", "application/json; charset=UTF-8")
                .body(JSONUtil.toJsonStr(req))
                .timeout(60_000)
                .execute()) {
            if (!response.isOk()) {
                log.warn("Chroma query HTTP {}: {}", response.getStatus(), response.body());
                return scores;
            }
            QueryResponse body = JSONUtil.toBean(response.body(), QueryResponse.class);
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
                    // skip non-numeric probe ids
                }
            }
        } catch (Exception ex) {
            log.warn("Chroma query 失败: {}", ex.getMessage());
        }
        return scores;
    }

    public void deleteByDocumentId(Long documentId) {
        if (documentId == null) {
            return;
        }
        DeleteRequest req = new DeleteRequest();
        req.setDocumentId(String.valueOf(documentId));
        postDelete(req);
    }

    public void deleteByIds(List<String> ids) {
        if (ids == null || ids.isEmpty()) {
            return;
        }
        DeleteRequest req = new DeleteRequest();
        req.setIds(ids);
        postDelete(req);
    }

    private void postDelete(DeleteRequest req) {
        try (HttpResponse response = HttpRequest.post(baseUrl() + "/rag/delete")
                .header("Content-Type", "application/json; charset=UTF-8")
                .body(JSONUtil.toJsonStr(req))
                .timeout(30_000)
                .execute()) {
            if (!response.isOk()) {
                throw new IllegalStateException("HTTP " + response.getStatus() + ": " + response.body());
            }
        }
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
