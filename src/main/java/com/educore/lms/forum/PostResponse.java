package com.educore.lms.forum;

import java.time.Instant;

public record PostResponse(
        Long id,
        Long threadId,
        Long authorId,
        String authorName,
        String body,
        boolean acceptedAnswer,
        Instant createdAt,
        Instant editedAt
) {
}
