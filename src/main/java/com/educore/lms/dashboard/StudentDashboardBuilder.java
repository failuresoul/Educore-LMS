package com.educore.lms.dashboard;

import com.educore.lms.course.CourseRepository;
import com.educore.lms.progress.ProgressService;
import com.educore.lms.progress.StudentProgressResponse;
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
    private final ProgressService progressService;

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

    protected List<StudentDashboardResponse.UpcomingDeadlineItem> findUpcomingDeadlines(User student) {
        return progressService.getStudentProgress(student.getEmail()).pendingTasks().stream()
                .map(task -> new StudentDashboardResponse.UpcomingDeadlineItem(
                        task.type().name(),
                        task.title(),
                        task.courseCode(),
                        task.dueAt()
                ))
                .toList();
    }

    protected StudentDashboardResponse.OverallGradeSummary calculateOverallGrade(User student) {
        StudentProgressResponse progress = progressService.getStudentProgress(student.getEmail());
        boolean hasGradedWork = progress.courses().stream()
                .anyMatch(c -> c.assignmentsGraded() > 0 || c.quizzesAttempted() > 0);
        if (progress.courses().isEmpty() || !hasGradedWork) {
            return new StudentDashboardResponse.OverallGradeSummary(null, "N/A", 0.0);
        }
        return new StudentDashboardResponse.OverallGradeSummary(
                progress.overallAveragePercent(),
                progress.overallLetterGrade(),
                progress.overallCgpa()
        );
    }
}
