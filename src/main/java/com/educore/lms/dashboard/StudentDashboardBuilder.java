package com.educore.lms.dashboard;

import com.educore.lms.course.CourseRepository;
import com.educore.lms.user.RoleName;
import com.educore.lms.user.User;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class StudentDashboardBuilder implements DashboardBuilder {

    private final CourseRepository courseRepository;
    private final DashboardMapper dashboardMapper;

    @Override
    public RoleName supports() {
        return RoleName.STUDENT;
    }

    @Override
    public DashboardResponse build(User user) {
        List<StudentDashboardResponse.StudentCourseSummary> enrolledCourses =
                courseRepository.findEnrolledCoursesByStudentId(user.getId())
                        .stream()
                        .map(dashboardMapper::toStudentCourseSummary)
                        .toList();

        List<StudentDashboardResponse.UpcomingDeadlineItem> upcomingDeadlines = findUpcomingDeadlines(user);
        StudentDashboardResponse.OverallGradeSummary overallGrade = calculateOverallGrade(user);

        return new StudentDashboardResponse(
                RoleName.STUDENT,
                user.getFullName(),
                user.getEmail(),
                enrolledCourses.size(),
                enrolledCourses,
                upcomingDeadlines,
                overallGrade
        );
    }

    /**
     * Placeholder hook for teammates implementing assignments and upcoming quiz deadlines.
     * Replace with assignment/quiz deadline aggregation once those features are merged.
     */
    protected List<StudentDashboardResponse.UpcomingDeadlineItem> findUpcomingDeadlines(User student) {
        return List.of();
    }

    /**
     * Placeholder hook for teammates implementing progress and overall grade aggregation
     * (using {@link com.educore.lms.common.util.GradeScale}).
     */
    protected StudentDashboardResponse.OverallGradeSummary calculateOverallGrade(User student) {
        return new StudentDashboardResponse.OverallGradeSummary(null, "N/A", 0.0);
    }
}
