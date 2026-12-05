package com.educore.lms.auth;

public record AuthResponse(
        String token,
        String tokenType,
        long expiresIn,
        UserSummaryResponse user
) {
}
