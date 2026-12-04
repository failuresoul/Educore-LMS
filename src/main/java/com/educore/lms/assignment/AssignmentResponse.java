package com.educore.lms.assignment;

import java.time.Instant;

public record AssignmentResponse(
        Long id,
        Long courseId,
        String courseTitle,
        String title,
        String instructions,
        Instant dueAt,
        double maxMarks,
        boolean allowLateSubmission,
        double latePenaltyPercent,
        boolean published,
        String attachmentUrl,
        Instant createdAt,
        Instant updatedAt
) {
}
