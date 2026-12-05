package com.educore.lms.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.educore.lms.user.Role;
import com.educore.lms.user.RoleName;
import com.educore.lms.user.User;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.userdetails.UserDetails;

class JwtServiceTest {

    private static final String TEST_SECRET =
            "ZWR1Y29yZS1sbXMtdGVzdC1qd3Qtc2VjcmV0LWtleS1kb25vdHVzZS1pbi1wcm9kLTI1NmJpdA==";

    @Test
    void generateToken_validUser_extractsEmailAndRolesAndValidates() {
        JwtService jwtService = new JwtService(TEST_SECRET, 3600000L);
        User user = User.builder()
                .fullName("Alice Teacher")
                .email("alice@educore.local")
                .password("encoded")
                .enabled(true)
                .roles(Set.of(Role.builder().name(RoleName.TEACHER).build()))
                .build();
        user.setId(1L);
        UserDetails userDetails = new CustomUserDetails(user);

        String token = jwtService.generateToken(user);

        assertThat(token).isNotBlank();
        assertThat(jwtService.isTokenValid(token)).isTrue();
        assertThat(jwtService.isTokenValid(token, userDetails)).isTrue();
        assertThat(jwtService.extractEmail(token)).isEqualTo("alice@educore.local");
        assertThat(jwtService.extractRoles(token)).containsExactly("TEACHER");
    }

    @Test
    void isTokenValid_expiredToken_returnsFalse() {
        JwtService expiredJwtService = new JwtService(TEST_SECRET, -1000L);
        String expiredToken = expiredJwtService.generateToken("expired@educore.local", List.of("STUDENT"));

        assertThat(expiredJwtService.isTokenValid(expiredToken)).isFalse();
    }

    @Test
    void isTokenValid_differentSigningKey_returnsFalse() {
        JwtService issuerService = new JwtService(TEST_SECRET, 3600000L);
        JwtService verifierService = new JwtService(
                "YW5vdGhlci1jb21wbGV0ZWx5LWRpZmZlcmVudC1zZWNyZXQta2V5LWZvci10ZXN0aW5nLTI1NmJpdA==",
                3600000L
        );

        String token = issuerService.generateToken("user@educore.local", List.of("STUDENT"));

        assertThat(verifierService.isTokenValid(token)).isFalse();
    }
}
