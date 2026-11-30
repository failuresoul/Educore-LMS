package com.educore.lms.enrollment;

import org.springframework.stereotype.Component;

@Component
public class EnrollmentMapper {

    public EnrollmentResponse toResponse(Enrollment enrollment) {
        Long studentId = enrollment.getStudent() != null ? enrollment.getStudent().getId() : null;
        String studentName = enrollment.getStudent() != null ? enrollment.getStudent().getFullName() : null;
        String studentEmail = enrollment.getStudent() != null ? enrollment.getStudent().getEmail() : null;

        Long courseId = enrollment.getCourse() != null ? enrollment.getCourse().getId() : null;
        String courseCode = enrollment.getCourse() != null ? enrollment.getCourse().getCode() : null;
        String courseTitle = enrollment.getCourse() != null ? enrollment.getCourse().getTitle() : null;

        return new EnrollmentResponse(
                enrollment.getId(),
                studentId,
                studentName,
                studentEmail,
                courseId,
                courseCode,
                courseTitle,
                enrollment.getEnrolledAt(),
                enrollment.getStatus()
        );
    }
}
