package com.educore.lms.auth;

import com.educore.lms.user.User;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class AuthMapper {

    private static final String TOKEN_TYPE = "Bearer";

    public UserSummaryResponse toUserSummary(User user) {
        List<String> roles = user.getRoles().stream()
                .map(role -> role.getName().name())
                .sorted()
                .toList();
        return new UserSummaryResponse(
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                roles
        );
    }

    public AuthResponse toAuthResponse(String token, long expiresIn, User user) {
        return new AuthResponse(
                token,
                TOKEN_TYPE,
                expiresIn,
                toUserSummary(user)
        );
    }
}
