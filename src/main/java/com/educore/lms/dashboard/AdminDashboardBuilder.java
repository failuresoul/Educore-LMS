package com.educore.lms.dashboard;

import com.educore.lms.course.CourseRepository;
import com.educore.lms.enrollment.EnrollmentRepository;
import com.educore.lms.user.RoleName;
import com.educore.lms.user.User;
import com.educore.lms.user.UserRepository;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class AdminDashboardBuilder implements DashboardBuilder {

    private final UserRepository userRepository;
    private final CourseRepository courseRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final DashboardMapper dashboardMapper;

    @Override
    public RoleName supports() {
        return RoleName.ADMIN;
    }

    @Override
    public DashboardResponse build(User user) {
        Map<String, Long> usersByRole = new LinkedHashMap<>();
        usersByRole.put(RoleName.ADMIN.name(), userRepository.countByRoleName(RoleName.ADMIN));
        usersByRole.put(RoleName.TEACHER.name(), userRepository.countByRoleName(RoleName.TEACHER));
        usersByRole.put(RoleName.STUDENT.name(), userRepository.countByRoleName(RoleName.STUDENT));

        long totalUsers = userRepository.count();
        long totalCourses = courseRepository.count();
        long totalEnrollments = enrollmentRepository.count();

        List<AdminDashboardResponse.LatestUserItem> latestUsers = userRepository.findTop5ByOrderByCreatedAtDesc()
                .stream()
                .map(dashboardMapper::toLatestUserItem)
                .toList();

        return new AdminDashboardResponse(
                RoleName.ADMIN,
                user.getFullName(),
                user.getEmail(),
                totalUsers,
                usersByRole,
                totalCourses,
                totalEnrollments,
                latestUsers
        );
    }
}
