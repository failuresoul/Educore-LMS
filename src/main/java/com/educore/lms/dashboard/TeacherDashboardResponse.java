package com.educore.lms.dashboard;

import com.educore.lms.user.RoleName;
import java.util.List;

public record TeacherDashboardResponse(
        RoleName role,
        String fullName,
        String email,
        long totalCourses,
        long totalEnrolledStudents,
        long pendingSubmissionsToGrade,
        List<TeacherCourseSummary> courses
) implements DashboardResponse {

    public record TeacherCourseSummary(
            Long id,
            String code,
            String title,
            boolean published,
            long enrolledStudents
    ) {
    }
}
