package com.educore.lms.dashboard;

import com.educore.lms.course.Course;
import com.educore.lms.user.User;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class DashboardMapper {

    public AdminDashboardResponse.LatestUserItem toLatestUserItem(User user) {
        List<String> roles = user.getRoles().stream()
                .map(role -> role.getName().name())
                .sorted()
                .toList();
        return new AdminDashboardResponse.LatestUserItem(
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                user.isEnabled(),
                roles,
                user.getCreatedAt()
        );
    }

    public TeacherDashboardResponse.TeacherCourseSummary toTeacherCourseSummary(
            Course course,
            long enrolledStudents
    ) {
        return new TeacherDashboardResponse.TeacherCourseSummary(
                course.getId(),
                course.getCode(),
                course.getTitle(),
                course.isPublished(),
                enrolledStudents
        );
    }

    public StudentDashboardResponse.StudentCourseSummary toStudentCourseSummary(Course course) {
        return new StudentDashboardResponse.StudentCourseSummary(
                course.getId(),
                course.getCode(),
                course.getTitle(),
                course.getCredit()
        );
    }
}
