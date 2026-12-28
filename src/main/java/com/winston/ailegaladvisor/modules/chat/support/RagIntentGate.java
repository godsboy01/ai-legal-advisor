package com.winston.ailegaladvisor.modules.chat.support;

import org.springframework.util.StringUtils;

import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 按需检索的本地意图门：明确闲聊直接跳过，明确法律问题直接检索，其余交给模型路由。
 */
final class RagIntentGate {

    enum Verdict {
        SKIP,
        RETRIEVE,
        UNSURE
    }

    private static final Pattern PUNCT = Pattern.compile("[\\s\\p{Punct}？?！!。，,、；;：:（）()【】\\[\\]《》\"'“”~～]+");

    private static final Set<String> CHITCHAT = Set.of(
            "你好", "您好", "在吗", "在不在", "谢谢", "感谢", "再见", "拜拜",
            "早上好", "下午好", "晚上好", "你是谁", "你能做什么", "你会什么",
            "hello", "hi", "hey", "thanks", "thankyou", "thank you"
    );

    private static final String[] LEGAL_CUES = {
            "合同", "押金", "租赁", "租房", "房东", "承租", "出租", "劳动", "工资", "辞退",
            "解除", "赔偿", "违约", "诉讼", "起诉", "法院", "仲裁", "法条", "民法典", "法规",
            "侵权", "工伤", "加班", "离婚", "继承", "借款", "利率", "退货", "维权", "权利",
            "义务", "违法", "犯罪", "律师", "判决", "保全", "管辖", "时效", "举证", "条款"
    };

    private RagIntentGate() {
    }

    static Verdict classify(String query) {
        if (!StringUtils.hasText(query)) {
            return Verdict.SKIP;
        }
        String normalized = normalize(query);
        if (!StringUtils.hasText(normalized)) {
            return Verdict.SKIP;
        }
        // 【学习】法律线索词优先于闲聊名单：句子里带「合同」时，即使夹着问候也要检索
        if (containsLegalCue(query) || containsLegalCue(normalized)) {
            return Verdict.RETRIEVE;
        }
        if (CHITCHAT.contains(normalized) || CHITCHAT.contains(query.trim().toLowerCase(Locale.ROOT))) {
            return Verdict.SKIP;
        }
        return Verdict.UNSURE;
    }

    private static boolean containsLegalCue(String text) {
        for (String cue : LEGAL_CUES) {
            if (text.contains(cue)) {
                return true;
            }
        }
        return false;
    }

    private static String normalize(String query) {
        return PUNCT.matcher(query.trim().toLowerCase(Locale.ROOT)).replaceAll("");
    }
}
