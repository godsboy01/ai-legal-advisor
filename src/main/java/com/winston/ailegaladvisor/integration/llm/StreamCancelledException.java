package com.winston.ailegaladvisor.integration.llm;

/**
 * 流式生成被取消（断连 / 用户停止）。
 */
public class StreamCancelledException extends RuntimeException {

    public StreamCancelledException() {
        super("stream cancelled");
    }
}
