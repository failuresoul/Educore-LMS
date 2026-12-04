package com.educore.lms.material;

import java.time.Instant;

/**
 * Response DTO combining extrinsic material state with shared {@link FileTypeInfo} flyweight metadata.
 */
public record MaterialResponse(
        Long id,
        Long moduleId,
        String title,
        String description,
        MaterialType type,
        String originalFileName,
        String contentType,
        Long sizeBytes,
        String url,
        FileTypeInfo fileType,
        Long uploadedById,
        String uploadedByName,
        Instant createdAt
) {
}
