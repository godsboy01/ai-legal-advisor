package com.winston.ailegaladvisor.integration.rag;

import java.util.List;

/**
 * 法规检索端口：按问句返回 topK 条引用。实现类负责词面或混合检索，本接口不含存储细节。
 */
public interface LawRetriever {

    List<LawCitation> retrieve(String query, int topK);
}
