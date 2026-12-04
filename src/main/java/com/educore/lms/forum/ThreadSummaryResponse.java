package com.educore.lms.forum;

import java.time.Instant;

public record ThreadSummaryResponse(
        Long id,
        Long courseId,
        Long authorId,
        String authorName,
        String title,
        ThreadType type,
        boolean resolved,
        boolean locked,
        int replyCount,
        Instant createdAt,
        Instant lastActivityAt
) {
}
