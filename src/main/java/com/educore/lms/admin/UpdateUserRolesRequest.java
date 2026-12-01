package com.educore.lms.admin;

import com.educore.lms.user.RoleName;
import jakarta.validation.constraints.NotEmpty;
import java.util.Set;

public record UpdateUserRolesRequest(
        @NotEmpty(message = "At least one role is required")
        Set<RoleName> roles
) {
}
