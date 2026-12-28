package com.winston.ailegaladvisor.integration.rag;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChromaStartupSyncTests {

    @Test
    void skipWhenCountsMatch() {
        assertTrue(KnowledgeRagStore.skipStartupUpsert(437, 437));
    }

    @Test
    void upsertWhenCountsDifferOrUnknown() {
        assertFalse(KnowledgeRagStore.skipStartupUpsert(436, 437));
        assertFalse(KnowledgeRagStore.skipStartupUpsert(null, 437));
        assertFalse(KnowledgeRagStore.skipStartupUpsert(0, 0));
    }
}
