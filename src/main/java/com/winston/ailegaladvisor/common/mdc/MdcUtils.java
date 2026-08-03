package com.winston.ailegaladvisor.common.mdc;

import org.slf4j.MDC;

import java.util.Map;
import java.util.concurrent.Callable;

/**
 * MDC 工具：请求线程 → 异步线程上下文拷贝。
 */
public final class MdcUtils {

    private MdcUtils() {
    }

    public static Runnable wrap(Runnable task) {
        Map<String, String> context = MDC.getCopyOfContextMap();
        return () -> {
            Map<String, String> previous = MDC.getCopyOfContextMap();
            if (context != null) {
                MDC.setContextMap(context);
            } else {
                MDC.clear();
            }
            try {
                task.run();
            } finally {
                if (previous != null) {
                    MDC.setContextMap(previous);
                } else {
                    MDC.clear();
                }
            }
        };
    }

    public static <T> Callable<T> wrap(Callable<T> task) {
        Map<String, String> context = MDC.getCopyOfContextMap();
        return () -> {
            Map<String, String> previous = MDC.getCopyOfContextMap();
            if (context != null) {
                MDC.setContextMap(context);
            } else {
                MDC.clear();
            }
            try {
                return task.call();
            } finally {
                if (previous != null) {
                    MDC.setContextMap(previous);
                } else {
                    MDC.clear();
                }
            }
        };
    }

    public static void putSessionId(Long sessionId) {
        if (sessionId != null) {
            MDC.put(MdcKeys.SESSION_ID, String.valueOf(sessionId));
        }
    }

    public static void putUserId(Long userId) {
        if (userId != null) {
            MDC.put(MdcKeys.USER_ID, String.valueOf(userId));
        }
    }
}
