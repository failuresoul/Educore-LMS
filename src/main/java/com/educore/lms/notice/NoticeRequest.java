package com.educore.lms.notice;

import jakarta.validation.constraints.NotBlank;
import java.time.Instant;

public record NoticeRequest(
        @NotBlank(message = "Notice title is required")
        String title,
        @NotBlank(message = "Notice content is required")
        String content,
        NoticePriority priority,
        Boolean pinned,
        Instant expiresAt
) {
}
