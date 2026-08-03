package com.winston.ailegaladvisor.common.ratelimit;

import org.springframework.stereotype.Component;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;

/**
 * 单机滑动窗口限流（进程内）。
 * <p>
 * 【学习·波次 C】无 Redis 时够用；多实例部署需换成 Redis / Bucket4j 分布式限流。
 */
@Component
public class SlidingWindowRateLimiter {

    private final ConcurrentHashMap<String, ConcurrentLinkedDeque<Long>> windows = new ConcurrentHashMap<>();

    /**
     * @param key        限流键，如 user:1:stream / ip:1.2.3.4:auth
     * @param limit      窗口内最大次数
     * @param windowMs   窗口毫秒
     * @return true 表示放行并记账；false 表示超限
     */
    public boolean tryAcquire(String key, int limit, long windowMs) {
        if (limit <= 0) {
            return true;
        }
        long now = System.currentTimeMillis();
        long cutoff = now - windowMs;
        ConcurrentLinkedDeque<Long> deque = windows.computeIfAbsent(key, k -> new ConcurrentLinkedDeque<>());
        synchronized (deque) {
            while (!deque.isEmpty() && deque.peekFirst() < cutoff) {
                deque.pollFirst();
            }
            if (deque.size() >= limit) {
                return false;
            }
            deque.addLast(now);
            return true;
        }
    }
}
