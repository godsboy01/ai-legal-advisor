package com.winston.ailegaladvisor.modules.knowledge.support;

/**
 * 切片中间结果（入库前）。
 *
 * @param content     正文
 * @param articleNo   法条号，如「第七百零三条」；窗口切片可为空
 * @param chapterPath 编/章/节路径，如「合同编 / 租赁合同」
 * @param chunkKind   ARTICLE | ARTICLE_PART | WINDOW
 */
public record LawChunkPiece(
        String content,
        String articleNo,
        String chapterPath,
        String chunkKind
) {
}
