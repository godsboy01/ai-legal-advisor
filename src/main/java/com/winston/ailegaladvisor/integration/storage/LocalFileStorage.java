package com.winston.ailegaladvisor.integration.storage;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

/**
 * 本地磁盘存储实现。
 * <p>
 * 【学习】路径形如 uploads/2026/08/{uuid}.pdf，禁止使用用户原始文件名，防路径穿越。
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "app.storage", name = "type", havingValue = "local", matchIfMissing = true)
public class LocalFileStorage implements FileStorage {

    private static final DateTimeFormatter MONTH_DIR = DateTimeFormatter.ofPattern("yyyy/MM");

    private final StorageProperties storageProperties;

    private Path root;

    @PostConstruct
    void init() throws IOException {
        root = Paths.get(storageProperties.getLocalDir()).toAbsolutePath().normalize();
        Files.createDirectories(root);
        log.info("【学习·Iter-4】本地文件存储已就绪 dir={}", root);
    }

    @Override
    public StoredObject store(InputStream data, String extension, String contentType) {
        String ext = normalizeExt(extension);
        String relative = LocalDate.now().format(MONTH_DIR) + "/" + UUID.randomUUID() + (ext.isEmpty() ? "" : "." + ext);
        Path target = resolveSafe(relative);
        try {
            Files.createDirectories(target.getParent());
            try (OutputStream out = Files.newOutputStream(target, StandardOpenOption.CREATE_NEW)) {
                long size = data.transferTo(out);
                return new StoredObject(relative.replace('\\', '/'), size);
            }
        } catch (IOException ex) {
            throw new IllegalStateException("本地存储写入失败: " + ex.getMessage(), ex);
        }
    }

    @Override
    public InputStream open(String storageKey) {
        Path path = resolveSafe(storageKey);
        if (!Files.isRegularFile(path)) {
            throw new IllegalStateException("文件不存在: " + storageKey);
        }
        try {
            return Files.newInputStream(path, StandardOpenOption.READ);
        } catch (IOException ex) {
            throw new IllegalStateException("本地存储读取失败: " + ex.getMessage(), ex);
        }
    }

    @Override
    public void delete(String storageKey) {
        Path path = resolveSafe(storageKey);
        try {
            Files.deleteIfExists(path);
        } catch (IOException ex) {
            log.warn("删除本地文件失败 key={}: {}", storageKey, ex.getMessage());
        }
    }

    private Path resolveSafe(String storageKey) {
        if (!StringUtils.hasText(storageKey)) {
            throw new IllegalArgumentException("storageKey 为空");
        }
        String key = storageKey.replace('\\', '/');
        if (key.contains("..") || key.startsWith("/")) {
            throw new IllegalArgumentException("非法 storageKey");
        }
        Path resolved = root.resolve(key).normalize();
        if (!resolved.startsWith(root)) {
            throw new IllegalArgumentException("非法 storageKey（越界）");
        }
        return resolved;
    }

    private static String normalizeExt(String extension) {
        if (!StringUtils.hasText(extension)) {
            return "";
        }
        String ext = extension.trim().toLowerCase();
        if (ext.startsWith(".")) {
            ext = ext.substring(1);
        }
        if (!ext.matches("[a-z0-9]{1,10}")) {
            return "";
        }
        return ext;
    }
}
