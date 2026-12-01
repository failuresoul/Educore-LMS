package com.educore.lms.storage;

/**
 * Metadata for a file persisted by a {@link StorageService} implementation.
 */
public record StoredFile(
        String storageKey,
        String originalName,
        String contentType,
        long size,
        String url
) {
}
