package com.winston.ailegaladvisor.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;
import java.util.concurrent.ThreadPoolExecutor;

/**
 * 异步任务配置（操作日志落库、聊天 SSE 等）。
 * <p>
 * 【学习】SSE 生成必须跑在独立有界池（chatStreamExecutor），不能占满 Tomcat 请求线程，
 * 也不能用无界 CachedThreadPool（高峰会把机器打满）。
 */
@Configuration
@EnableAsync
public class AsyncConfig {

    @Bean(name = "opLogExecutor")
    public Executor opLogExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(500);
        executor.setThreadNamePrefix("oplog-");
        executor.initialize();
        return executor;
    }

    /**
     * 【学习】聊天流式有界池：满了 AbortPolicy → ChatService 捕获后提示「系统繁忙」。
     */
    @Bean(name = "chatStreamExecutor")
    public Executor chatStreamExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(4);
        executor.setMaxPoolSize(16);
        executor.setQueueCapacity(100);
        executor.setThreadNamePrefix("chat-sse-");
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.AbortPolicy());
        executor.initialize();
        return executor;
    }
}
