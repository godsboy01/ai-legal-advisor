package com.winston.ailegaladvisor.integration.rag;

/**
 * 检索命中引用（给 Prompt / SSE / 前端）。
 */
public record LawCitation(String id, String title, String source, String content, double score) {
}
