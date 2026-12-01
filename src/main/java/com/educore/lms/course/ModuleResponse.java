package com.educore.lms.course;

import java.time.Instant;

public record ModuleResponse(
        Long id,
        Long courseId,
        String title,
        String description,
        int position,
        Instant createdAt,
        Instant updatedAt
) {}
