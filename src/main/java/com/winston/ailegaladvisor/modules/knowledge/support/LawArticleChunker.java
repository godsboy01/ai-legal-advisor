package com.winston.ailegaladvisor.modules.knowledge.support;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * P1：优先按「第×条」法条级切片；识别不到足够条目标记时回退窗口切片。
 * <p>
 * 【学习】「片段N」是窗口序号；「第N条」才是法条号。过长单条再按窗口二次切，仍保留同一 articleNo。
 */
@Component
@RequiredArgsConstructor
public class LawArticleChunker {

    /** 至少识别到这么多条才采用法条策略，否则回退窗口（避免误切） */
    private static final int MIN_ARTICLES_FOR_STRATEGY = 2;

    private static final Pattern ARTICLE = Pattern.compile(
            "第[一二三四五六七八九十百千万零〇两0-9]+条(?:之[一二三四五六七八九十百千万零〇两0-9]+)?");

    private static final Pattern CHAPTER = Pattern.compile(
            "第[一二三四五六七八九十百千万零〇两0-9]+(?:编|章|节)[^\\n]{0,48}");

    private final TextChunker textChunker;

    /**
     * @param text      全文
     * @param chunkSize 单片上限（过长条二次切、以及窗口回退时使用）
     * @param overlap   窗口重叠
     */
    public List<LawChunkPiece> chunk(String text, int chunkSize, int overlap) {
        if (!StringUtils.hasText(text)) {
            return List.of();
        }
        String normalized = text.replace("\r\n", "\n").replace('\r', '\n').trim();
        List<ArticleHit> articles = findArticles(normalized);
        if (articles.size() < MIN_ARTICLES_FOR_STRATEGY) {
            return windowPieces(normalized, chunkSize, overlap);
        }

        List<LawChunkPiece> pieces = new ArrayList<>();
        // 前言：第一条之前的非空正文
        String preamble = normalized.substring(0, articles.get(0).start()).trim();
        if (preamble.length() >= 40) {
            pieces.addAll(splitLong(
                    preamble, null, resolveChapter(normalized, 0, articles.get(0).start()), "WINDOW",
                    chunkSize, overlap));
        }

        for (int i = 0; i < articles.size(); i++) {
            ArticleHit hit = articles.get(i);
            int end = i + 1 < articles.size() ? articles.get(i + 1).start() : normalized.length();
            String body = normalized.substring(hit.start(), end).trim();
            if (body.isEmpty()) {
                continue;
            }
            String chapter = resolveChapter(normalized, 0, hit.start());
            String kind = body.length() > Math.max(chunkSize, 400) * 2L ? "ARTICLE_PART" : "ARTICLE";
            if (body.length() <= Math.max(chunkSize * 2, 1200)) {
                pieces.add(new LawChunkPiece(body, hit.articleNo(), chapter, "ARTICLE"));
            } else {
                pieces.addAll(splitLong(body, hit.articleNo(), chapter, kind, chunkSize, overlap));
            }
        }
        return pieces.isEmpty() ? windowPieces(normalized, chunkSize, overlap) : List.copyOf(pieces);
    }

    private List<LawChunkPiece> windowPieces(String text, int chunkSize, int overlap) {
        List<String> parts = textChunker.chunk(text, chunkSize, overlap);
        List<LawChunkPiece> pieces = new ArrayList<>(parts.size());
        for (String part : parts) {
            pieces.add(new LawChunkPiece(part, null, null, "WINDOW"));
        }
        return List.copyOf(pieces);
    }

    private List<LawChunkPiece> splitLong(
            String body,
            String articleNo,
            String chapterPath,
            String kind,
            int chunkSize,
            int overlap) {
        List<String> parts = textChunker.chunk(body, chunkSize, overlap);
        if (parts.size() <= 1) {
            return List.of(new LawChunkPiece(body, articleNo, chapterPath,
                    articleNo == null ? "WINDOW" : "ARTICLE"));
        }
        List<LawChunkPiece> pieces = new ArrayList<>(parts.size());
        String partKind = articleNo == null ? "WINDOW" : (StringUtils.hasText(kind) ? kind : "ARTICLE_PART");
        for (String part : parts) {
            pieces.add(new LawChunkPiece(part, articleNo, chapterPath, partKind));
        }
        return pieces;
    }

    private static List<ArticleHit> findArticles(String text) {
        Matcher matcher = ARTICLE.matcher(text);
        List<ArticleHit> hits = new ArrayList<>();
        while (matcher.find()) {
            // 行首或前一字符为空白/换行/标点时更像条目标题，避免正文里「见第一百条」误切
            int start = matcher.start();
            if (start > 0) {
                char prev = text.charAt(start - 1);
                if (Character.isLetterOrDigit(prev) || isChineseChar(prev)) {
                    continue;
                }
            }
            hits.add(new ArticleHit(start, matcher.group()));
        }
        return hits;
    }

    /**
     * 取条目前最近的编/章/节标题，拼成路径（最多三级）。
     */
    private static String resolveChapter(String text, int from, int articleStart) {
        if (articleStart <= from) {
            return null;
        }
        String region = text.substring(from, articleStart);
        Matcher matcher = CHAPTER.matcher(region);
        String bian = null;
        String zhang = null;
        String jie = null;
        while (matcher.find()) {
            String label = matcher.group().trim().replaceAll("\\s+", " ");
            if (label.contains("编")) {
                bian = compactChapter(label);
                zhang = null;
                jie = null;
            } else if (label.contains("章")) {
                zhang = compactChapter(label);
                jie = null;
            } else if (label.contains("节")) {
                jie = compactChapter(label);
            }
        }
        List<String> parts = new ArrayList<>(3);
        if (StringUtils.hasText(bian)) {
            parts.add(bian);
        }
        if (StringUtils.hasText(zhang)) {
            parts.add(zhang);
        }
        if (StringUtils.hasText(jie)) {
            parts.add(jie);
        }
        return parts.isEmpty() ? null : String.join(" / ", parts);
    }

    private static String compactChapter(String label) {
        String trimmed = label.trim();
        return trimmed.length() <= 48 ? trimmed : trimmed.substring(0, 48);
    }

    private static boolean isChineseChar(char c) {
        Character.UnicodeBlock block = Character.UnicodeBlock.of(c);
        return block == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS
                || block == Character.UnicodeBlock.CJK_COMPATIBILITY_IDEOGRAPHS
                || block == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS_EXTENSION_A;
    }

    private record ArticleHit(int start, String articleNo) {
    }
}
