package com.winston.ailegaladvisor.integration.storage;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 文件存储配置。
 * <p>
 * 【学习·Iter-4】type=local 走本地盘；后续 type=oss 时换实现，业务层不变。
 */
@Data
@Component
@ConfigurationProperties(prefix = "app.storage")
public class StorageProperties {

    /** local | oss（oss 待接入） */
    private String type = "local";

    private String localDir = "uploads";

    private int maxFileSizeMb = 10;

    private List<String> allowedContentTypes = new ArrayList<>(List.of(
            "application/pdf",
            "image/png",
            "image/jpeg",
            "image/jpg",
            "text/plain"
    ));

    private List<String> allowedExtensions = new ArrayList<>(List.of(
            "pdf", "png", "jpg", "jpeg", "txt"
    ));
}
