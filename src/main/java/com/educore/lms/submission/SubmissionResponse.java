package com.educore.lms.submission;

import java.time.Instant;

public record SubmissionResponse(
        Long id,
        Long assignmentId,
        String assignmentTitle,
        Long courseId,
        String courseCode,
        Long studentId,
        String studentName,
        String studentEmail,
        String originalFileName,
        Instant submittedAt,
        boolean late,
        SubmissionStatus status,
        Double marksObtained,
        Double finalMarks,
        String letterGrade,
        String feedback,
        Instant gradedAt,
        Long gradedById,
        String gradedByName
) {
}
