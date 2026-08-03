package com.winston.ailegaladvisor.integration.storage;

import java.io.InputStream;

/**
 * 文件存储端口（本地 / 后续阿里云 OSS 共用此接口）。
 * <p>
 * 【学习·Iter-4】业务只认 storageKey，不关心字节落在磁盘还是对象存储。
 */
public interface FileStorage {

    /**
     * @param data        文件流
     * @param extension   不含点的后缀，如 pdf
     * @param contentType MIME
     */
    StoredObject store(InputStream data, String extension, String contentType);

    InputStream open(String storageKey);

    void delete(String storageKey);
}
