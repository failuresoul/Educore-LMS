package com.educore.lms.material;

import org.springframework.core.io.Resource;

/**
 * Payload returned when streaming a material file for download.
 */
public record MaterialDownload(
        Resource resource,
        String filename,
        String contentType
) {
}
