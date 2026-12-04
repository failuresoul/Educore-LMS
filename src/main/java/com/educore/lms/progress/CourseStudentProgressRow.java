package com.educore.lms.progress;

public record CourseStudentProgressRow(
        Long studentId,
        String studentName,
        String studentEmail,
        CourseProgress progress
) {
}
