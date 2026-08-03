package com.winston.ailegaladvisor.modules.chat.support;

import org.springframework.stereotype.Component;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 会话级流式生成互斥与取消标记。
 * <p>
 * 【学习】波次 A 的核心小工具，两件事：
 * 1. generating：同一 session 同时只允许一条生成链路（CAS 抢锁）
 * 2. cancelled：停止按钮 / 断线后置位，推送侧读到后不再往客户端写 delta
 * <p>
 * 注意：这是进程内内存态；多实例部署要换成 Redis 等分布式协调（后续波次）。
 */
@Component
public class StreamGenerationGuard {

    /** 【学习】sessionId → 是否正在生成 */
    private final ConcurrentHashMap<Long, AtomicBoolean> generating = new ConcurrentHashMap<>();
    /** 【学习】sessionId → 是否已请求取消 */
    private final ConcurrentHashMap<Long, AtomicBoolean> cancelled = new ConcurrentHashMap<>();

    /**
     * 【学习】尝试占用会话生成权；失败则上层抛 409 CONFLICT。
     */
    public boolean tryBegin(Long sessionId) {
        AtomicBoolean flag = generating.computeIfAbsent(sessionId, id -> new AtomicBoolean(false));
        if (!flag.compareAndSet(false, true)) {
            return false;
        }
        cancelled.put(sessionId, new AtomicBoolean(false));
        return true;
    }

    /**
     * 【学习】生成结束（成功/失败/取消）后必须调用，否则会话会一直「占着」。
     */
    public void end(Long sessionId) {
        generating.remove(sessionId);
        cancelled.remove(sessionId);
    }

    /** 【学习】只置位，不立刻杀线程；由 stream 回调轮询 isCancelled。 */
    public void requestCancel(Long sessionId) {
        AtomicBoolean flag = cancelled.get(sessionId);
        if (flag != null) {
            flag.set(true);
        }
    }

    public boolean isCancelled(Long sessionId) {
        AtomicBoolean flag = cancelled.get(sessionId);
        return flag != null && flag.get();
    }

    public boolean isGenerating(Long sessionId) {
        AtomicBoolean flag = generating.get(sessionId);
        return flag != null && flag.get();
    }
}
