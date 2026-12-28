package com.winston.ailegaladvisor.integration.rag;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import com.winston.ailegaladvisor.eval.EvalJsonl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CitationRerankerTests {

    static Stream<JSONObject> retrieveSet() {
        return EvalJsonl.load("eval/regression-retrieve.jsonl").stream();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("retrieveSet")
    void retrieveRegressionSet(JSONObject row) {
        JSONObject expect = row.getJSONObject("expect");
        int topK = expect.getInt("topK", 3);
        List<LawCitation> ranked = CitationReranker.rerank(row.getStr("query"), candidates(row.getJSONArray("candidates")), topK);

        if (expect.containsKey("topK")) {
            assertEquals(expect.getInt("topK"), ranked.size(), row.getStr("id"));
        }
        if (expect.containsKey("topId")) {
            assertFalse(ranked.isEmpty(), row.getStr("id") + " 重排结果为空");
            assertEquals(expect.getStr("topId"), ranked.get(0).id(), row.getStr("id"));
        }
        if (expect.containsKey("mustContain")) {
            String needle = expect.getStr("mustContain");
            assertTrue(ranked.get(0).content().contains(needle) || ranked.get(0).title().contains(needle),
                    row.getStr("id") + " 首位应含 " + needle + " 实际=" + ranked.get(0));
        }
        if (expect.containsKey("mustNotTopId")) {
            assertTrue(ranked.stream().noneMatch(item -> expect.getStr("mustNotTopId").equals(item.id())),
                    row.getStr("id") + " 不应再保留 " + expect.getStr("mustNotTopId"));
        }
    }

    @Test
    void depositQueryPrefersChunkContainingDepositTerm() {
        LawCitation neighbor = new LawCitation(
                "doc-1#1",
                "租赁期限",
                "民法典",
                "租赁期限届满，承租人应当返还租赁物。返还的租赁物应当符合约定状态。",
                0.92);
        LawCitation deposit = new LawCitation(
                "doc-1#2",
                "押金返还",
                "房屋租赁规定",
                "租赁期限届满，出租人应当返还押金。承租人请求返还押金的，应予支持。",
                0.61);

        List<LawCitation> ranked = CitationReranker.rerank("房东到期不退押金怎么办", List.of(neighbor, deposit), 3);

        assertEquals("doc-1#2", ranked.get(0).id());
        assertTrue(ranked.stream().noneMatch(item -> "doc-1#1".equals(item.id())));
    }

    @Test
    void keepsTopKWhenNoDistinctiveHit() {
        LawCitation first = new LawCitation("a", "合同", "s", "当事人应当按照约定履行义务。", 0.8);
        LawCitation second = new LawCitation("b", "通知", "s", "主张解除合同的，应当通知对方。", 0.5);

        List<LawCitation> ranked = CitationReranker.rerank("合同履行", List.of(first, second), 1);

        assertEquals(1, ranked.size());
    }

    private static List<LawCitation> candidates(JSONArray array) {
        List<LawCitation> list = new ArrayList<>();
        for (int i = 0; i < array.size(); i++) {
            JSONObject item = array.getJSONObject(i);
            list.add(new LawCitation(
                    item.getStr("id"),
                    item.getStr("title"),
                    item.getStr("source"),
                    item.getStr("content"),
                    item.getDouble("score")));
        }
        return list;
    }
}
