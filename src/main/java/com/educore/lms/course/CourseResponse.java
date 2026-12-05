package com.educore.lms.course;

import java.time.Instant;

public record CourseResponse(
        Long id,
        String code,
        String title,
        String description,
        double credit,
        boolean published,
        Long teacherId,
        String teacherName,
        int moduleCount,
        long enrolledCount,
        Instant createdAt,
        Instant updatedAt
) {}
