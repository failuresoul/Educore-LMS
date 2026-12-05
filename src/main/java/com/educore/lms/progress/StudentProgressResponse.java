package com.educore.lms.progress;

import java.util.List;

public record StudentProgressResponse(
        Long studentId,
        String studentName,
        String studentEmail,
        double overallCgpa,
        double overallAveragePercent,
        String overallLetterGrade,
        List<CourseProgress> courses,
        List<PendingTask> pendingTasks
) {
}
