package com.educore.lms.forum;

import java.time.Instant;
import java.util.List;

public record ThreadDetailResponse(
        Long id,
        Long courseId,
        String courseTitle,
        Long authorId,
        String authorName,
        String title,
        String body,
        ThreadType type,
        boolean resolved,
        boolean locked,
        Instant createdAt,
        Instant updatedAt,
        Instant lastActivityAt,
        List<PostResponse> posts
) {
}
