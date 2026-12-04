package com.educore.lms.progress;

import java.time.Instant;

public record PendingTask(
        PendingTaskType type,
        Long itemId,
        String title,
        Long courseId,
        String courseCode,
        String courseTitle,
        Instant dueAt,
        boolean overdue
) {
}
