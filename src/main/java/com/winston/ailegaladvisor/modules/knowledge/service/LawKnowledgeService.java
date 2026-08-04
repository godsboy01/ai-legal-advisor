package com.winston.ailegaladvisor.modules.knowledge.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.winston.ailegaladvisor.common.exception.BusinessException;
import com.winston.ailegaladvisor.common.result.ResultCode;
import com.winston.ailegaladvisor.integration.rag.KnowledgeRagStore;
import com.winston.ailegaladvisor.integration.rag.RagProperties;
import com.winston.ailegaladvisor.integration.storage.FileStorage;
import com.winston.ailegaladvisor.integration.storage.StoredObject;
import com.winston.ailegaladvisor.modules.knowledge.domain.LawCategory;
import com.winston.ailegaladvisor.modules.knowledge.dto.LawCategoryResponse;
import com.winston.ailegaladvisor.modules.knowledge.dto.LawChunkResponse;
import com.winston.ailegaladvisor.modules.knowledge.dto.LawDocumentResponse;
import com.winston.ailegaladvisor.modules.knowledge.entity.LawChunkRecord;
import com.winston.ailegaladvisor.modules.knowledge.entity.LawDocument;
import com.winston.ailegaladvisor.modules.knowledge.mapper.LawChunkMapper;
import com.winston.ailegaladvisor.modules.knowledge.mapper.LawDocumentMapper;
import com.winston.ailegaladvisor.modules.knowledge.support.DocumentTextExtractor;
import com.winston.ailegaladvisor.modules.knowledge.support.TextChunker;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 法律文献知识库：分类上传 → 抽文本 → 切片落库 → 入检索索引。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class LawKnowledgeService {

    private static final Set<String> ALLOWED_EXT = Set.of("pdf", "txt", "md", "docx", "doc");
    private static final long MAX_BYTES = 10L * 1024 * 1024;

    private final LawDocumentMapper lawDocumentMapper;
    private final LawChunkMapper lawChunkMapper;
    private final FileStorage fileStorage;
    private final DocumentTextExtractor textExtractor;
    private final TextChunker textChunker;
    private final KnowledgeRagStore knowledgeRagStore;
    private final RagProperties ragProperties;

    public List<LawCategoryResponse> listCategories() {
        return Arrays.stream(LawCategory.values()).map(c -> {
            LawCategoryResponse item = new LawCategoryResponse();
            item.setCode(c.getCode());
            item.setLabel(c.getLabel());
            return item;
        }).toList();
    }

    public List<LawDocumentResponse> list(String category) {
        LambdaQueryWrapper<LawDocument> query = new LambdaQueryWrapper<LawDocument>()
                .ne(LawDocument::getStatus, "DELETED")
                .orderByDesc(LawDocument::getId);
        if (StringUtils.hasText(category)) {
            query.eq(LawDocument::getCategory, category.trim().toUpperCase(Locale.ROOT));
        }
        return lawDocumentMapper.selectList(query).stream().map(this::toDocResponse).toList();
    }

    public LawDocumentResponse detail(Long id, boolean withChunks) {
        LawDocument doc = requireActive(id);
        LawDocumentResponse response = toDocResponse(doc);
        if (withChunks) {
            List<LawChunkRecord> chunks = lawChunkMapper.selectList(new LambdaQueryWrapper<LawChunkRecord>()
                    .eq(LawChunkRecord::getDocumentId, id)
                    .eq(LawChunkRecord::getStatus, "ACTIVE")
                    .orderByAsc(LawChunkRecord::getChunkIndex));
            response.setChunks(chunks.stream().map(this::toChunkResponse).toList());
        }
        return response;
    }

    @Transactional
    public LawDocumentResponse upload(Long userId, MultipartFile file, String categoryCode, String title) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), "请选择法律文献文件");
        }
        LawCategory category = LawCategory.fromCode(categoryCode)
                .orElseThrow(() -> new BusinessException(ResultCode.BAD_REQUEST.getCode(), "无效的文献分类"));
        if (file.getSize() > MAX_BYTES) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), "文件过大，最大 10MB");
        }
        String originalName = StringUtils.hasText(file.getOriginalFilename())
                ? file.getOriginalFilename().trim()
                : "unnamed.txt";
        String ext = extensionOf(originalName);
        if (!ALLOWED_EXT.contains(ext)) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), "仅支持 pdf / docx / doc / txt / md");
        }

        String docTitle = StringUtils.hasText(title) ? title.trim() : stripExtension(originalName);
        String contentType = StringUtils.hasText(file.getContentType())
                ? file.getContentType()
                : "application/octet-stream";

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (Exception ex) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), "读取上传文件失败");
        }
        StoredObject stored;
        String plainText;
        try (InputStream storeIn = new ByteArrayInputStream(bytes);
             InputStream extractIn = new ByteArrayInputStream(bytes)) {
            stored = fileStorage.store(storeIn, ext, contentType);
            plainText = textExtractor.extract(extractIn, originalName, contentType);
        } catch (Exception ex) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), "无法解析文献文本：" + ex.getMessage());
        }
        if (!StringUtils.hasText(plainText) || plainText.length() < 20) {
            try {
                fileStorage.delete(stored.storageKey());
            } catch (Exception ignored) {
                // ignore
            }
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), "未提取到有效文本，请检查文件内容");
        }

        int chunkSize = Math.max(400, ragProperties.getMaxChunkChars());
        List<String> pieces = textChunker.chunk(plainText, chunkSize, chunkSize / 5);
        if (pieces.isEmpty()) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), "切片结果为空");
        }

        LawDocument doc = new LawDocument();
        doc.setUserId(userId);
        doc.setTitle(truncate(docTitle, 255));
        doc.setCategory(category.getCode());
        doc.setOriginalName(truncate(originalName, 255));
        doc.setContentType(contentType);
        doc.setSizeBytes(stored.sizeBytes());
        doc.setStorageKey(stored.storageKey());
        doc.setChunkCount(pieces.size());
        doc.setStatus("ACTIVE");
        doc.setCreatedAt(LocalDateTime.now());
        lawDocumentMapper.insert(doc);

        String source = category.getLabel() + " · " + doc.getOriginalName();
        List<LawChunkRecord> records = new ArrayList<>();
        for (int i = 0; i < pieces.size(); i++) {
            LawChunkRecord chunk = new LawChunkRecord();
            chunk.setDocumentId(doc.getId());
            chunk.setChunkIndex(i);
            chunk.setTitle(doc.getTitle() + "（片段" + (i + 1) + "）");
            chunk.setSource(source);
            chunk.setContent(pieces.get(i));
            chunk.setStatus("ACTIVE");
            chunk.setCreatedAt(LocalDateTime.now());
            lawChunkMapper.insert(chunk);
            records.add(chunk);
        }
        knowledgeRagStore.upsertChunks(records);
        log.info("法律文献已入库 documentId={} chunks={} category={}", doc.getId(), records.size(), category);
        return detail(doc.getId(), false);
    }

    @Transactional
    public void delete(Long userId, Long id) {
        LawDocument doc = requireActive(id);
        // 学习项目：登录用户可管理知识库；后续可加管理员角色
        if (userId == null) {
            throw new BusinessException(ResultCode.UNAUTHORIZED);
        }
        doc.setStatus("DELETED");
        lawDocumentMapper.updateById(doc);
        List<LawChunkRecord> chunks = lawChunkMapper.selectList(new LambdaQueryWrapper<LawChunkRecord>()
                .eq(LawChunkRecord::getDocumentId, id)
                .eq(LawChunkRecord::getStatus, "ACTIVE"));
        for (LawChunkRecord chunk : chunks) {
            chunk.setStatus("DELETED");
            lawChunkMapper.updateById(chunk);
        }
        knowledgeRagStore.removeByDocumentId(id);
        try {
            fileStorage.delete(doc.getStorageKey());
        } catch (Exception ex) {
            log.warn("删除文献物理文件失败 id={}: {}", id, ex.getMessage());
        }
    }

    private LawDocument requireActive(Long id) {
        LawDocument doc = lawDocumentMapper.selectById(id);
        if (doc == null || "DELETED".equals(doc.getStatus())) {
            throw new BusinessException(ResultCode.NOT_FOUND.getCode(), "文献不存在");
        }
        return doc;
    }

    private LawDocumentResponse toDocResponse(LawDocument doc) {
        LawDocumentResponse response = new LawDocumentResponse();
        response.setId(doc.getId());
        response.setTitle(doc.getTitle());
        response.setCategory(doc.getCategory());
        response.setCategoryLabel(LawCategory.fromCode(doc.getCategory()).map(LawCategory::getLabel).orElse(doc.getCategory()));
        response.setOriginalName(doc.getOriginalName());
        response.setContentType(doc.getContentType());
        response.setSizeBytes(doc.getSizeBytes());
        response.setChunkCount(doc.getChunkCount());
        response.setStatus(doc.getStatus());
        response.setErrorMsg(doc.getErrorMsg());
        response.setCreatedAt(doc.getCreatedAt());
        return response;
    }

    private LawChunkResponse toChunkResponse(LawChunkRecord chunk) {
        LawChunkResponse response = new LawChunkResponse();
        response.setId(chunk.getId());
        response.setChunkIndex(chunk.getChunkIndex());
        response.setTitle(chunk.getTitle());
        response.setSource(chunk.getSource());
        response.setContent(chunk.getContent());
        return response;
    }

    private static String extensionOf(String name) {
        int idx = name.lastIndexOf('.');
        if (idx < 0 || idx == name.length() - 1) {
            return "";
        }
        return name.substring(idx + 1).toLowerCase(Locale.ROOT);
    }

    private static String stripExtension(String name) {
        int idx = name.lastIndexOf('.');
        return idx > 0 ? name.substring(0, idx) : name;
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return "";
        }
        return value.length() <= max ? value : value.substring(0, max);
    }
}
