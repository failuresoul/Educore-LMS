package com.educore.lms.storage;

public record StoredFile(
        String storageKey,
        String originalName,
        String contentType,
        long size,
        String url
) {
}
