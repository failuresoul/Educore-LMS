package com.educore.lms.dashboard;

import com.educore.lms.user.RoleName;
import java.time.Instant;
import java.util.List;
import java.util.Map;

public record AdminDashboardResponse(
        RoleName role,
        String fullName,
        String email,
        long totalUsers,
        Map<String, Long> usersByRole,
        long totalCourses,
        long totalEnrollments,
        List<LatestUserItem> latestUsers
) implements DashboardResponse {

    public record LatestUserItem(
            Long id,
            String fullName,
            String email,
            boolean enabled,
            List<String> roles,
            Instant createdAt
    ) {
    }
}
