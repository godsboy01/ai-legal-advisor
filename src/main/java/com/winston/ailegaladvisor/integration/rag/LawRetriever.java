package com.winston.ailegaladvisor.integration.rag;

import java.util.List;

/**
 * 法规检索端口。
 */
public interface LawRetriever {

    List<LawCitation> retrieve(String query, int topK);
}
