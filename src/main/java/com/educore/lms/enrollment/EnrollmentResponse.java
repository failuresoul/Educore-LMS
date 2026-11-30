package com.educore.lms.enrollment;

import java.time.Instant;

public record EnrollmentResponse(
        Long id,
        Long studentId,
        String studentName,
        String studentEmail,
        Long courseId,
        String courseCode,
        String courseTitle,
        Instant enrolledAt,
        EnrollmentStatus status
) {}
