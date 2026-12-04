package com.educore.lms.dashboard;

import com.educore.lms.user.RoleName;
import java.time.Instant;
import java.util.List;

public record StudentDashboardResponse(
        RoleName role,
        String fullName,
        String email,
        int enrolledCourseCount,
        List<StudentCourseSummary> enrolledCourses,
        List<UpcomingDeadlineItem> upcomingDeadlines,
        OverallGradeSummary overallGrade
) implements DashboardResponse {

    public record StudentCourseSummary(
            Long id,
            String code,
            String title,
            double credit
    ) {
    }

    public record UpcomingDeadlineItem(
            String type,
            String title,
            String courseCode,
            Instant dueAt
    ) {
    }

    public record OverallGradeSummary(
            Double averagePercent,
            String letterGrade,
            double gradePoint
    ) {
    }
}
