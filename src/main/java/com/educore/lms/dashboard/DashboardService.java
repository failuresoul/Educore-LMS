package com.educore.lms.dashboard;

import com.educore.lms.common.exception.BadRequestException;
import com.educore.lms.common.exception.ResourceNotFoundException;
import com.educore.lms.user.Role;
import com.educore.lms.user.RoleName;
import com.educore.lms.user.User;
import com.educore.lms.user.UserRepository;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class DashboardService {

    private static final List<RoleName> ROLE_PRIORITY = List.of(
            RoleName.ADMIN,
            RoleName.TEACHER,
            RoleName.STUDENT
    );

    private final UserRepository userRepository;
    private final DashboardFactory dashboardFactory;

    @Transactional(readOnly = true)
    public DashboardResponse getDashboardForUser(String email) {
        String normalizedEmail = email == null ? "" : email.trim().toLowerCase();
        User user = userRepository.findByEmail(normalizedEmail)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with email: " + normalizedEmail));

        RoleName highestRole = resolveHighestRole(user);
        return dashboardFactory.getBuilder(highestRole).build(user);
    }

    private RoleName resolveHighestRole(User user) {
        Set<RoleName> assignedRoles = user.getRoles().stream()
                .map(Role::getName)
                .collect(Collectors.toSet());

        for (RoleName candidate : ROLE_PRIORITY) {
            if (assignedRoles.contains(candidate)) {
                return candidate;
            }
        }
        throw new BadRequestException("User has no assigned role for dashboard access");
    }
}
