package com.educore.lms.notice;

import java.time.Instant;

public record NoticeResponse(
        Long id,
        String title,
        String content,
        Long courseId,
        String courseTitle,
        Long authorId,
        String authorName,
        boolean pinned,
        NoticePriority priority,
        Instant publishedAt,
        Instant expiresAt,
        Instant createdAt,
        Instant updatedAt
) {
}
