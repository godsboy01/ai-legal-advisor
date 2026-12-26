package com.winston.ailegaladvisor.integration.rag;

import java.util.List;

/**
 * 知识切片读取端口。实现放在业务模块。
 */
public interface LawChunkSource {

    List<LawChunkSnapshot> loadActive();
}
