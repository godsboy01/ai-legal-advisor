package com.winston.ailegaladvisor.common.mdc;

/**
 * MDC 键名约定（波次 C）。
 * <p>
 * 【学习】日志 pattern 用 %X{traceId} 等取出；按 sessionId 可串起一次对话全链路。
 */
public final class MdcKeys {

    public static final String TRACE_ID = "traceId";
    public static final String USER_ID = "userId";
    public static final String SESSION_ID = "sessionId";

    private MdcKeys() {
    }
}
