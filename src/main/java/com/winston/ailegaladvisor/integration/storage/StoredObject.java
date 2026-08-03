package com.winston.ailegaladvisor.integration.storage;

/**
 * 一次写入存储后的结果。
 */
public record StoredObject(String storageKey, long sizeBytes) {
}
