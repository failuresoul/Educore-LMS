package com.educore.lms.auth;

import java.util.List;

public record UserSummaryResponse(
        Long id,
        String fullName,
        String email,
        List<String> roles
) {
}
