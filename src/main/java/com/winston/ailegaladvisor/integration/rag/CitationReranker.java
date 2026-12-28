package com.winston.ailegaladvisor.integration.rag;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 对召回候选做关键词重排：优先保留问句里的区分词（如「押金」），压低相邻法条噪声。
 */
final class CitationReranker {

    private CitationReranker() {
    }

    static List<LawCitation> rerank(String query, List<LawCitation> candidates, int topK) {
        if (candidates == null || candidates.isEmpty() || topK <= 0) {
            return List.of();
        }
        List<LawCitation> pool = new ArrayList<>(candidates);
        Set<String> distinctive = LexicalScorer.distinctiveTokens(query);
        Set<String> present = tokensPresentInAny(pool, distinctive);
        // 【学习】先用问句里最长且库中出现过的区分词收窄候选，再按原分+词面分重排
        Set<String> core = longestPresent(present);
        if (!core.isEmpty()) {
            List<LawCitation> filtered = new ArrayList<>();
            for (LawCitation citation : pool) {
                if (containsAny(citation, core)) {
                    filtered.add(citation);
                }
            }
            if (!filtered.isEmpty()) {
                pool = filtered;
            }
        }
        Set<String> tokens = LexicalScorer.tokenize(query);
        double maxOriginal = pool.stream().mapToDouble(LawCitation::score).max().orElse(0D);
        double maxLexical = 0D;
        List<Scored> scored = new ArrayList<>();
        for (LawCitation citation : pool) {
            double lexical = LexicalScorer.score(citation.title(), citation.content(), tokens, query);
            maxLexical = Math.max(maxLexical, lexical);
            scored.add(new Scored(citation, lexical));
        }
        List<LawCitation> ranked = new ArrayList<>();
        for (Scored item : scored) {
            double originalNorm = maxOriginal > 0 ? item.citation.score() / maxOriginal : 0D;
            double lexicalNorm = maxLexical > 0 ? item.lexical / maxLexical : 0D;
            double combined = 0.45 * originalNorm + 0.55 * lexicalNorm;
            ranked.add(new LawCitation(
                    item.citation.id(),
                    item.citation.title(),
                    item.citation.source(),
                    item.citation.content(),
                    combined));
        }
        ranked.sort(Comparator.comparingDouble(LawCitation::score).reversed());
        if (ranked.size() > topK) {
            return List.copyOf(ranked.subList(0, topK));
        }
        return List.copyOf(ranked);
    }

    private static Set<String> longestPresent(Set<String> present) {
        if (present == null || present.isEmpty()) {
            return Set.of();
        }
        int maxLen = present.stream().mapToInt(String::length).max().orElse(0);
        Set<String> core = new HashSet<>();
        for (String token : present) {
            if (token.length() == maxLen) {
                core.add(token);
            }
        }
        return core;
    }

    private static Set<String> tokensPresentInAny(List<LawCitation> citations, Set<String> tokens) {
        Set<String> present = new HashSet<>();
        for (String token : tokens) {
            for (LawCitation citation : citations) {
                if (haystack(citation).contains(token)) {
                    present.add(token);
                    break;
                }
            }
        }
        return present;
    }

    private static boolean containsAny(LawCitation citation, Set<String> tokens) {
        String hay = haystack(citation);
        for (String token : tokens) {
            if (hay.contains(token)) {
                return true;
            }
        }
        return false;
    }

    private static String haystack(LawCitation citation) {
        return (nullToEmpty(citation.title()) + " " + nullToEmpty(citation.content())).toLowerCase(Locale.ROOT);
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private record Scored(LawCitation citation, double lexical) {
    }
}
