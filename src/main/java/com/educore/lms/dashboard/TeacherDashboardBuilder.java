package com.educore.lms.dashboard;

import com.educore.lms.course.Course;
import com.educore.lms.course.CourseRepository;
import com.educore.lms.enrollment.EnrollmentRepository;
import com.educore.lms.enrollment.EnrollmentStatus;
import com.educore.lms.submission.SubmissionRepository;
import com.educore.lms.submission.SubmissionStatus;
import com.educore.lms.user.RoleName;
import com.educore.lms.user.User;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class TeacherDashboardBuilder implements DashboardBuilder {

    private final CourseRepository courseRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final SubmissionRepository submissionRepository;
    private final DashboardMapper dashboardMapper;

    @Override
    public RoleName supports() {
        return RoleName.TEACHER;
    }

    @Override
    public DashboardResponse build(User user) {
        List<Course> teacherCourses = courseRepository.findByTeacherIdOrderByCreatedAtDesc(user.getId());

        List<TeacherDashboardResponse.TeacherCourseSummary> courseSummaries = teacherCourses.stream()
                .map(course -> {
                    long enrolled = enrollmentRepository.countByCourseIdAndStatus(
                            course.getId(),
                            EnrollmentStatus.ACTIVE
                    );
                    return dashboardMapper.toTeacherCourseSummary(course, enrolled);
                })
                .toList();

        long totalEnrolledStudents = courseSummaries.stream()
                .mapToLong(TeacherDashboardResponse.TeacherCourseSummary::enrolledStudents)
                .sum();

        long pendingSubmissionsToGrade = countPendingSubmissionsToGrade(user);

        return new TeacherDashboardResponse(
                RoleName.TEACHER,
                user.getFullName(),
                user.getEmail(),
                courseSummaries.size(),
                totalEnrolledStudents,
                pendingSubmissionsToGrade,
                courseSummaries
        );
    }

    protected long countPendingSubmissionsToGrade(User teacher) {
        return submissionRepository.countByAssignmentCourseTeacherIdAndStatus(
                teacher.getId(),
                SubmissionStatus.SUBMITTED
        );
    }
}
