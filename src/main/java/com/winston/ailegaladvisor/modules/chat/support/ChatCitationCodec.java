package com.winston.ailegaladvisor.modules.chat.support;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.winston.ailegaladvisor.integration.rag.LawCitation;
import com.winston.ailegaladvisor.modules.chat.dto.CitationResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 助手消息引用的 JSON 编解码。落库与 SSE 共用同一字段集合。
 * 落库空列表写 null，SSE 空列表写 []；解析失败回空列表，不打断对话。
 */
@Slf4j
public final class ChatCitationCodec {

    private ChatCitationCodec() {
    }

    public static String toJson(List<LawCitation> citations) {
        // 【学习】落库空引用写 null，和「尚未生成引用」的旧消息字段一致
        if (citations == null || citations.isEmpty()) {
            return null;
        }
        return JSONUtil.toJsonStr(toMaps(citations));
    }

    public static String toSseJson(List<LawCitation> citations) {
        // 【学习】SSE 空引用必须给 []，前端按数组解析；这里不能跟落库一样回 null
        if (citations == null || citations.isEmpty()) {
            return "[]";
        }
        return JSONUtil.toJsonStr(toMaps(citations));
    }

    public static List<CitationResponse> fromJson(String json) {
        if (!StringUtils.hasText(json)) {
            return List.of();
        }
        try {
            JSONArray array = JSONUtil.parseArray(json);
            List<CitationResponse> rows = new ArrayList<>();
            for (int i = 0; i < array.size(); i++) {
                JSONObject obj = array.getJSONObject(i);
                if (obj == null) {
                    continue;
                }
                CitationResponse row = new CitationResponse();
                row.setId(nullToEmpty(obj.getStr("id")));
                row.setTitle(nullToEmpty(obj.getStr("title")));
                row.setSource(nullToEmpty(obj.getStr("source")));
                row.setContent(nullToEmpty(obj.getStr("content")));
                rows.add(row);
            }
            return rows;
        } catch (Exception ex) {
            log.warn("解析 citations_json 失败: {}", ex.getMessage());
            return List.of();
        }
    }

    public static List<CitationResponse> toResponses(List<LawCitation> citations) {
        if (citations == null || citations.isEmpty()) {
            return List.of();
        }
        List<CitationResponse> rows = new ArrayList<>();
        for (LawCitation citation : citations) {
            CitationResponse row = new CitationResponse();
            row.setId(nullToEmpty(citation.id()));
            row.setTitle(nullToEmpty(citation.title()));
            row.setSource(nullToEmpty(citation.source()));
            row.setContent(nullToEmpty(citation.content()));
            rows.add(row);
        }
        return rows;
    }

    private static List<Map<String, String>> toMaps(List<LawCitation> citations) {
        List<Map<String, String>> rows = new ArrayList<>();
        for (LawCitation citation : citations) {
            Map<String, String> row = new LinkedHashMap<>();
            row.put("id", nullToEmpty(citation.id()));
            row.put("title", nullToEmpty(citation.title()));
            row.put("source", nullToEmpty(citation.source()));
            row.put("content", nullToEmpty(citation.content()));
            rows.add(row);
        }
        return rows;
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
