package com.winston.ailegaladvisor.integration.rag;

import org.springframework.util.StringUtils;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 中文关键词打分（无向量时的共用逻辑）。
 * <p>
 * 【学习】短 bigram 如「合同」过于泛化，会把租房问题误打到劳动合同；
 * 对弱词降权，并对 3～4 字主题片段加权。
 */
final class LexicalScorer {

    private static final Pattern SPLIT = Pattern.compile("[\\s\\p{Punct}？?！!。，,、；;：:（）()【】\\[\\]《》\"'“”]+");

    /** 法律文本里极常见、单独命中几乎无区分度的二字片 */
    private static final Set<String> WEAK_TOKENS = Set.of(
            "合同", "规定", "可以", "应当", "法律", "当事人", "情形", "期限", "书面", "通知",
            "内容", "办法", "相关", "一般", "其他", "或者", "以及", "进行", "发生", "存在",
            "依据", "根据", "本法", "以上", "以下", "之日", "之日起", "怎么办", "如何", "什么"
    );

    private LexicalScorer() {
    }

    static Set<String> tokenize(String query) {
        Set<String> tokens = new HashSet<>();
        if (!StringUtils.hasText(query)) {
            return tokens;
        }
        String normalized = SPLIT.matcher(query.trim()).replaceAll(" ").trim();
        if (!StringUtils.hasText(normalized)) {
            return tokens;
        }
        for (String part : normalized.split("\\s+")) {
            if (part.length() >= 2) {
                tokens.add(part.toLowerCase(Locale.ROOT));
            }
            int[] cps = part.codePoints().toArray();
            for (int i = 0; i < cps.length - 1; i++) {
                tokens.add(new String(cps, i, 2).toLowerCase(Locale.ROOT));
            }
            for (int i = 0; i < cps.length - 2; i++) {
                tokens.add(new String(cps, i, 3).toLowerCase(Locale.ROOT));
            }
            for (int i = 0; i < cps.length - 3; i++) {
                tokens.add(new String(cps, i, 4).toLowerCase(Locale.ROOT));
            }
        }
        return tokens;
    }

    static double score(String title, String content, Set<String> tokens, String rawQuery) {
        String titleNorm = nullToEmpty(title).toLowerCase(Locale.ROOT);
        String contentNorm = nullToEmpty(content).toLowerCase(Locale.ROOT);
        String hay = titleNorm + " " + contentNorm;
        String q = nullToEmpty(rawQuery).toLowerCase(Locale.ROOT);
        double score = 0;

        if (q.length() >= 4 && hay.contains(q)) {
            score += 12;
        }

        for (String token : tokens) {
            if (token.length() < 2 || !hay.contains(token)) {
                continue;
            }
            double weight = tokenWeight(token);
            if (weight <= 0) {
                continue;
            }
            score += weight;
            if (titleNorm.contains(token)) {
                score += weight * 0.8;
            }
        }
        return score;
    }

    /**
     * 相对阈值过滤：丢掉明显弱于最佳命中的噪声片段。
     */
    static boolean passRelativeThreshold(double score, double maxScore) {
        if (maxScore <= 0 || score <= 0) {
            return false;
        }
        // 最佳分较低时（短问）放宽；最佳分高时要求至少 45%
        double ratio = maxScore < 8 ? 0.35 : 0.45;
        return score >= maxScore * ratio;
    }

    /**
     * 用户问句点名「第×条」且切片带同条号时加权，利于精确召回。
     */
    static double articleBonus(String rawQuery, String articleNo) {
        if (!StringUtils.hasText(rawQuery) || !StringUtils.hasText(articleNo)) {
            return 0;
        }
        String q = rawQuery.trim();
        String article = articleNo.trim();
        if (q.contains(article)) {
            return 18;
        }
        // 问句写「第703条」、库中存「第七百零三条」时不做汉字换算，留给向量侧；此处仅精确包含
        return 0;
    }

    static Set<String> distinctiveTokens(String query) {
        Set<String> tokens = new HashSet<>();
        for (String token : tokenize(query)) {
            if (token.length() >= 2 && tokenWeight(token) >= 1.6) {
                tokens.add(token);
            }
        }
        return tokens;
    }

    static double tokenWeight(String token) {
        if (WEAK_TOKENS.contains(token)) {
            return 0.15;
        }
        int len = token.length();
        if (len >= 4) {
            return 4.0;
        }
        if (len == 3) {
            return 2.8;
        }
        // 二字：押金/租房/房东等应保留较高权重；弱词已在上面降权
        return 1.6;
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
