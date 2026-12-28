package com.winston.ailegaladvisor.modules.file.support;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.winston.ailegaladvisor.integration.llm.LlmProperties;
import com.winston.ailegaladvisor.integration.storage.FileStorage;
import com.winston.ailegaladvisor.modules.file.entity.UserFile;
import com.winston.ailegaladvisor.modules.file.mapper.UserFileMapper;
import com.winston.ailegaladvisor.modules.knowledge.support.DocumentTextExtractor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.io.InputStream;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 读取会话挂载材料并拼成 Prompt 上下文。不依赖 ChatService，避免与 FileService 成环。
 * 每轮最多 5 份；图片不做 OCR，只给占位说明。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SessionMaterialReader {

    /** 【学习】单轮最多注入 5 份材料，避免 Prompt 被附件正文占满 */
    private static final int MAX_FILES = 5;

    private final UserFileMapper userFileMapper;
    private final FileStorage fileStorage;
    private final DocumentTextExtractor textExtractor;
    private final LlmProperties llmProperties;
    private final Map<Long, String> extractCache = new ConcurrentHashMap<>();

    public String buildContextBlock(Long sessionId) {
        if (sessionId == null) {
            return "";
        }
        List<UserFile> files = userFileMapper.selectList(new LambdaQueryWrapper<UserFile>()
                .eq(UserFile::getSessionId, sessionId)
                .eq(UserFile::getStatus, "ACTIVE")
                .orderByAsc(UserFile::getId)
                .last("LIMIT " + MAX_FILES));
        if (files == null || files.isEmpty()) {
            return "";
        }
        // 【学习】材料预算约占上下文 1/4，给法规引用和历史对话留位置
        int budget = Math.max(800, llmProperties.getMaxContextChars() / 4);
        StringBuilder sb = new StringBuilder();
        sb.append("以下是本会话用户上传的材料。回答时应优先依据这些材料中的事实；");
        sb.append("材料未写明的内容不要编造。图片若无法读取文字，请明确说明。\n");
        int used = sb.length();
        int index = 1;
        for (UserFile file : files) {
            String body = readBody(file);
            String block = "\n[材料" + index++ + "] " + nullToEmpty(file.getOriginalName()) + "\n" + body + "\n";
            if (used + block.length() > budget && used > sb.length()) {
                sb.append("\n（其余材料因上下文长度限制未全部注入）\n");
                break;
            }
            if (block.length() > budget - used) {
                int keep = Math.max(0, budget - used - 20);
                block = block.substring(0, Math.min(block.length(), keep)) + "...\n";
            }
            sb.append(block);
            used += block.length();
        }
        return sb.toString().trim();
    }

    private String readBody(UserFile file) {
        if (file.getId() != null && extractCache.containsKey(file.getId())) {
            return extractCache.get(file.getId());
        }
        String name = nullToEmpty(file.getOriginalName());
        String ext = extensionOf(name);
        if (isImage(ext, file.getContentType())) {
            // 【学习】当前没有 OCR；图片只给占位说明，禁止模型编造图中文字
            String note = "（图片材料，当前未做文字识别，请结合用户陈述理解，不要臆造图中文字。）";
            cache(file.getId(), note);
            return note;
        }
        try (InputStream in = fileStorage.open(file.getStorageKey())) {
            String text = textExtractor.extract(in, name, file.getContentType());
            if (!StringUtils.hasText(text)) {
                text = "（未能抽出可用正文）";
            }
            cache(file.getId(), text);
            return text;
        } catch (Exception ex) {
            log.warn("读取会话材料失败 fileId={}: {}", file.getId(), ex.getMessage());
            return "（读取失败，无法使用该材料正文）";
        }
    }

    private void cache(Long fileId, String text) {
        if (fileId != null) {
            extractCache.put(fileId, text);
        }
    }

    private static boolean isImage(String ext, String contentType) {
        String ct = contentType == null ? "" : contentType.toLowerCase(Locale.ROOT);
        return "png".equals(ext) || "jpg".equals(ext) || "jpeg".equals(ext) || ct.startsWith("image/");
    }

    private static String extensionOf(String name) {
        int idx = name.lastIndexOf('.');
        if (idx < 0 || idx == name.length() - 1) {
            return "";
        }
        return name.substring(idx + 1).toLowerCase(Locale.ROOT);
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
