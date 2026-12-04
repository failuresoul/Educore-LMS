package com.educore.lms.submission;

import org.springframework.core.io.Resource;

public record SubmissionDownload(
        Resource resource,
        String filename,
        String contentType
) {
}
