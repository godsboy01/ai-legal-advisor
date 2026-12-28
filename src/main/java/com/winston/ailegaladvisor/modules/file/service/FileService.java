package com.winston.ailegaladvisor.modules.file.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.winston.ailegaladvisor.common.exception.BusinessException;
import com.winston.ailegaladvisor.common.result.ResultCode;
import com.winston.ailegaladvisor.integration.storage.FileStorage;
import com.winston.ailegaladvisor.integration.storage.StorageProperties;
import com.winston.ailegaladvisor.integration.storage.StoredObject;
import com.winston.ailegaladvisor.modules.chat.service.ChatService;
import com.winston.ailegaladvisor.modules.file.dto.FileResponse;
import com.winston.ailegaladvisor.modules.file.entity.UserFile;
import com.winston.ailegaladvisor.modules.file.mapper.UserFileMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.InputStreamResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 材料上传业务。
 * <p>
 * 【学习·Iter-4】校验 → FileStorage.store → 写 user_file；下载始终校验 user_id。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FileService {

    private final UserFileMapper userFileMapper;
    private final FileStorage fileStorage;
    private final StorageProperties storageProperties;
    private final ChatService chatService;

    public FileResponse upload(Long userId, MultipartFile file, Long sessionId) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), "请选择要上传的文件");
        }
        if (sessionId != null) {
            chatService.assertOwnedSession(userId, sessionId);
        }

        String originalName = StringUtils.hasText(file.getOriginalFilename())
                ? file.getOriginalFilename().trim()
                : "unnamed";
        String extension = extractExtension(originalName);
        validateFile(file, extension);

        String contentType = StringUtils.hasText(file.getContentType())
                ? file.getContentType()
                : MediaType.APPLICATION_OCTET_STREAM_VALUE;

        StoredObject stored;
        try (InputStream in = file.getInputStream()) {
            stored = fileStorage.store(in, extension, contentType);
        } catch (IOException ex) {
            throw new BusinessException(ResultCode.INTERNAL_ERROR.getCode(), "读取上传内容失败");
        } catch (IllegalStateException | IllegalArgumentException ex) {
            throw new BusinessException(ResultCode.INTERNAL_ERROR.getCode(), ex.getMessage());
        }

        UserFile entity = new UserFile();
        entity.setUserId(userId);
        entity.setSessionId(sessionId);
        entity.setOriginalName(truncateName(originalName));
        entity.setContentType(contentType);
        entity.setSizeBytes(stored.sizeBytes());
        entity.setStorageKey(stored.storageKey());
        entity.setStatus("ACTIVE");
        entity.setCreatedAt(LocalDateTime.now());
        try {
            userFileMapper.insert(entity);
        } catch (RuntimeException ex) {
            // 【学习】物理文件已写入但落库失败时要删掉孤儿对象，避免磁盘残留
            try {
                fileStorage.delete(stored.storageKey());
            } catch (Exception cleanupEx) {
                log.warn("材料落库失败后清理物理文件失败 key={}: {}", stored.storageKey(), cleanupEx.getMessage());
            }
            throw ex;
        }

        log.info("材料上传成功 fileId={} sessionId={} size={}", entity.getId(), sessionId, stored.sizeBytes());
        return toResponse(entity);
    }

    public List<FileResponse> list(Long userId, Long sessionId) {
        if (sessionId != null) {
            chatService.assertOwnedSession(userId, sessionId);
        }
        LambdaQueryWrapper<UserFile> query = new LambdaQueryWrapper<UserFile>()
                .eq(UserFile::getUserId, userId)
                .eq(UserFile::getStatus, "ACTIVE")
                .orderByDesc(UserFile::getId);
        if (sessionId != null) {
            query.eq(UserFile::getSessionId, sessionId);
        }
        return userFileMapper.selectList(query).stream().map(this::toResponse).toList();
    }

    public FileResponse getMeta(Long userId, Long fileId) {
        return toResponse(requireOwnedActiveFile(userId, fileId));
    }

    public ResponseEntity<Resource> download(Long userId, Long fileId) {
        UserFile entity = requireOwnedActiveFile(userId, fileId);
        InputStream stream;
        try {
            stream = fileStorage.open(entity.getStorageKey());
        } catch (IllegalStateException | IllegalArgumentException ex) {
            throw new BusinessException(ResultCode.NOT_FOUND.getCode(), "文件内容不存在");
        }
        // 【学习】URLEncoder 会把空格编成 +，RFC 5987 的 filename* 需要 %20
        String encoded = URLEncoder.encode(entity.getOriginalName(), StandardCharsets.UTF_8)
                .replace("+", "%20");
        MediaType mediaType;
        try {
            mediaType = MediaType.parseMediaType(entity.getContentType());
        } catch (Exception ex) {
            mediaType = MediaType.APPLICATION_OCTET_STREAM;
        }
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename*=UTF-8''" + encoded)
                .contentType(mediaType)
                .contentLength(entity.getSizeBytes() == null ? -1 : entity.getSizeBytes())
                .body(new InputStreamResource(stream));
    }

    public void delete(Long userId, Long fileId) {
        UserFile entity = requireOwnedActiveFile(userId, fileId);
        entity.setStatus("DELETED");
        userFileMapper.updateById(entity);
        try {
            fileStorage.delete(entity.getStorageKey());
        } catch (Exception ex) {
            log.warn("删除物理文件失败 fileId={}: {}", fileId, ex.getMessage());
        }
        log.info("材料已删除 fileId={}", fileId);
    }

    /**
     * 会话硬删除时解绑材料（保留文件记录，session_id 置空）。
     */
    public void unbindSession(Long sessionId) {
        if (sessionId == null) {
            return;
        }
        userFileMapper.update(null, new LambdaUpdateWrapper<UserFile>()
                .eq(UserFile::getSessionId, sessionId)
                .set(UserFile::getSessionId, null));
    }

    private void validateFile(MultipartFile file, String extension) {
        long maxBytes = Math.max(1, storageProperties.getMaxFileSizeMb()) * 1024L * 1024L;
        if (file.getSize() > maxBytes) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(),
                    "文件过大，最大允许 " + storageProperties.getMaxFileSizeMb() + "MB");
        }
        Set<String> allowedExt = storageProperties.getAllowedExtensions().stream()
                .map(s -> s.toLowerCase(Locale.ROOT))
                .collect(Collectors.toSet());
        if (!allowedExt.contains(extension.toLowerCase(Locale.ROOT))) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(),
                    "不支持的文件类型，允许: " + String.join(", ", allowedExt));
        }
        String contentType = file.getContentType();
        if (StringUtils.hasText(contentType)) {
            Set<String> allowedTypes = storageProperties.getAllowedContentTypes().stream()
                    .map(s -> s.toLowerCase(Locale.ROOT))
                    .collect(Collectors.toSet());
            // 部分浏览器对 txt/pdf 的 MIME 不稳定，扩展名已通过则放行常见兜底
            String ct = contentType.toLowerCase(Locale.ROOT);
            if (!allowedTypes.contains(ct)
                    && !"application/octet-stream".equals(ct)) {
                throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), "不支持的文件 MIME 类型");
            }
        }
    }

    private UserFile requireOwnedActiveFile(Long userId, Long fileId) {
        UserFile entity = userFileMapper.selectById(fileId);
        // 【学习】非本人文件也回 404，不暴露「文件存在但不属于你」
        if (entity == null
                || !userId.equals(entity.getUserId())
                || !"ACTIVE".equals(entity.getStatus())) {
            throw new BusinessException(ResultCode.NOT_FOUND.getCode(), "文件不存在");
        }
        return entity;
    }

    private FileResponse toResponse(UserFile entity) {
        FileResponse response = new FileResponse();
        response.setId(entity.getId());
        response.setSessionId(entity.getSessionId());
        response.setOriginalName(entity.getOriginalName());
        response.setContentType(entity.getContentType());
        response.setSizeBytes(entity.getSizeBytes());
        response.setCreatedAt(entity.getCreatedAt());
        return response;
    }

    private static String extractExtension(String originalName) {
        int idx = originalName.lastIndexOf('.');
        if (idx < 0 || idx == originalName.length() - 1) {
            return "";
        }
        return originalName.substring(idx + 1).toLowerCase(Locale.ROOT);
    }

    private static String truncateName(String name) {
        return name.length() <= 255 ? name : name.substring(0, 255);
    }
}
