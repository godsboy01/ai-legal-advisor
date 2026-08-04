package com.winston.ailegaladvisor.modules.knowledge.support;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;

/**
 * 按字符窗口切片（带重叠），便于向量/关键词检索。
 */
@Component
public class TextChunker {

    public List<String> chunk(String text, int chunkSize, int overlap) {
        if (!StringUtils.hasText(text)) {
            return List.of();
        }
        int size = Math.max(200, chunkSize);
        int ov = Math.max(0, Math.min(overlap, size / 2));
        String normalized = text.trim();
        if (normalized.length() <= size) {
            return List.of(normalized);
        }
        List<String> parts = new ArrayList<>();
        int start = 0;
        while (start < normalized.length()) {
            int end = Math.min(normalized.length(), start + size);
            // 尽量在段落/句号处断开
            if (end < normalized.length()) {
                int breakAt = Math.max(
                        normalized.lastIndexOf('\n', end),
                        Math.max(normalized.lastIndexOf('。', end), normalized.lastIndexOf('；', end)));
                if (breakAt > start + size / 3) {
                    end = breakAt + 1;
                }
            }
            String piece = normalized.substring(start, end).trim();
            if (!piece.isEmpty()) {
                parts.add(piece);
            }
            if (end >= normalized.length()) {
                break;
            }
            start = Math.max(end - ov, start + 1);
        }
        return parts;
    }
}
