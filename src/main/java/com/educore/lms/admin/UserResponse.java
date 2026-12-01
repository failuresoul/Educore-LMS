package com.educore.lms.admin;

import java.time.Instant;
import java.util.List;

public record UserResponse(
        Long id,
        String fullName,
        String email,
        boolean enabled,
        List<String> roles,
        Instant createdAt,
        Instant updatedAt
) {
}
