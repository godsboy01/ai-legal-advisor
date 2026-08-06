package com.winston.ailegaladvisor.modules.knowledge.support;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * P1 法条切片单元测试。
 */
class LawArticleChunkerTest {

    private final LawArticleChunker chunker = new LawArticleChunker(new TextChunker());

    @Test
    void shouldSplitByArticleAndKeepChapterPath() {
        String text = """
                第三编 合同
                第十三章 租赁合同
                第七百零三条 租赁合同是出租人将租赁物交付承租人使用、收益，承租人支付租金的合同。
                第七百零四条 租赁合同的内容一般包括租赁物的名称、数量、用途、租赁期限、租金以及租赁物维修等条款。
                第七百零五条 租赁期限不得超过二十年。超过二十年的，超过部分无效。
                """;
        List<LawChunkPiece> pieces = chunker.chunk(text, 800, 160);
        assertTrue(pieces.size() >= 3);
        assertTrue(pieces.stream().anyMatch(p -> "第七百零三条".equals(p.articleNo())));
        assertTrue(pieces.stream().anyMatch(p -> "第七百零五条".equals(p.articleNo())));
        LawChunkPiece first = pieces.stream()
                .filter(p -> "第七百零三条".equals(p.articleNo()))
                .findFirst()
                .orElseThrow();
        assertEquals("ARTICLE", first.chunkKind());
        assertTrue(first.chapterPath() != null && first.chapterPath().contains("租赁合同"));
        assertTrue(first.content().contains("出租人"));
    }

    @Test
    void shouldFallbackToWindowWhenFewArticles() {
        String text = "这是一份案例分析。文中偶尔提到见第一百条，但整体不是法典结构。"
                + "当事人就押金返还发生争议，法院认为应依据合同约定处理。".repeat(5);
        List<LawChunkPiece> pieces = chunker.chunk(text, 400, 80);
        assertFalse(pieces.isEmpty());
        assertTrue(pieces.stream().allMatch(p -> "WINDOW".equals(p.chunkKind())));
    }
}
