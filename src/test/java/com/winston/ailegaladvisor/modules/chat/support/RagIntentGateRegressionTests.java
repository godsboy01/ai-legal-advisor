package com.winston.ailegaladvisor.modules.chat.support;

import cn.hutool.json.JSONObject;
import com.winston.ailegaladvisor.eval.EvalJsonl;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RagIntentGateRegressionTests {

    static Stream<JSONObject> regressionSet() {
        return EvalJsonl.load("eval/regression-intent.jsonl").stream();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("regressionSet")
    void regressionSet(JSONObject row) {
        String query = row.getStr("query");
        RagIntentGate.Verdict expected = RagIntentGate.Verdict.valueOf(row.getJSONObject("expect").getStr("intent"));
        assertEquals(expected, RagIntentGate.classify(query), row.getStr("id") + " query=" + query);
    }
}
