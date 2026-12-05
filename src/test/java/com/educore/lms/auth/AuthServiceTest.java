package com.educore.lms.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.educore.lms.common.exception.BadRequestException;
import com.educore.lms.common.exception.ConflictException;
import com.educore.lms.security.JwtService;
import com.educore.lms.security.TokenDenylistService;
import com.educore.lms.user.Role;
import com.educore.lms.user.RoleName;
import com.educore.lms.user.RoleRepository;
import com.educore.lms.user.User;
import com.educore.lms.user.UserRepository;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private RoleRepository roleRepository;

    @Mock
    private JwtService jwtService;

    @Mock
    private TokenDenylistService tokenDenylistService;

    private PasswordEncoder passwordEncoder;
    private AuthMapper authMapper;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        passwordEncoder = new BCryptPasswordEncoder(4);
        authMapper = new AuthMapper();
        authService = new AuthService(
                userRepository,
                roleRepository,
                passwordEncoder,
                jwtService,
                tokenDenylistService,
                authMapper,
                new SimpleMeterRegistry()
        );
    }

    @Test
    void register_validStudentRequest_returnsAuthResponse() {
        RegisterRequest request = new RegisterRequest(
                "Jane Doe",
                "Jane.Doe@example.com",
                "StrongPass123",
                RoleName.STUDENT
        );
        Role studentRole = Role.builder().name(RoleName.STUDENT).build();
        studentRole.setId(3L);

        when(userRepository.existsByEmail("jane.doe@example.com")).thenReturn(false);
        when(roleRepository.findByName(RoleName.STUDENT)).thenReturn(Optional.of(studentRole));
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> {
            User saved = invocation.getArgument(0);
            saved.setId(10L);
            return saved;
        });
        when(jwtService.generateToken(any(User.class))).thenReturn("mock-jwt-token");
        when(jwtService.getExpirationMs()).thenReturn(3600000L);

        AuthResponse response = authService.register(request);

        assertThat(response.token()).isEqualTo("mock-jwt-token");
        assertThat(response.tokenType()).isEqualTo("Bearer");
        assertThat(response.expiresIn()).isEqualTo(3600000L);
        assertThat(response.user().id()).isEqualTo(10L);
        assertThat(response.user().fullName()).isEqualTo("Jane Doe");
        assertThat(response.user().email()).isEqualTo("jane.doe@example.com");
        assertThat(response.user().roles()).containsExactly("STUDENT");
    }

    @Test
    void register_duplicateEmail_throwsConflictException() {
        RegisterRequest request = new RegisterRequest(
                "Jane Doe",
                "existing@example.com",
                "StrongPass123",
                RoleName.STUDENT
        );
        when(userRepository.existsByEmail("existing@example.com")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(request))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("already exists");

        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void register_adminRoleRequested_throwsBadRequestException() {
        RegisterRequest request = new RegisterRequest(
                "Admin WannaBe",
                "admin.attempt@example.com",
                "StrongPass123",
                RoleName.ADMIN
        );

        assertThatThrownBy(() -> authService.register(request))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("ADMIN");

        verify(userRepository, never()).existsByEmail(any());
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void register_validTeacherRequest_encodesPasswordWithBCrypt() {
        RegisterRequest request = new RegisterRequest(
                "Prof. Smith",
                "smith@example.com",
                "PlainSecret99",
                RoleName.TEACHER
        );
        Role teacherRole = Role.builder().name(RoleName.TEACHER).build();

        when(userRepository.existsByEmail("smith@example.com")).thenReturn(false);
        when(roleRepository.findByName(RoleName.TEACHER)).thenReturn(Optional.of(teacherRole));
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> {
            User saved = invocation.getArgument(0);
            saved.setId(20L);
            return saved;
        });
        when(jwtService.generateToken(any(User.class))).thenReturn("teacher-jwt");
        when(jwtService.getExpirationMs()).thenReturn(3600000L);

        authService.register(request);

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(userCaptor.capture());
        String savedPassword = userCaptor.getValue().getPassword();

        assertThat(savedPassword).isNotEqualTo("PlainSecret99");
        assertThat(savedPassword).startsWith("$2a$");
        assertThat(passwordEncoder.matches("PlainSecret99", savedPassword)).isTrue();
    }

    @Test
    void login_wrongPassword_throwsBadCredentialsException() {
        Role studentRole = Role.builder().name(RoleName.STUDENT).build();
        User user = User.builder()
                .fullName("Jane Doe")
                .email("jane@example.com")
                .password(passwordEncoder.encode("CorrectPass123"))
                .enabled(true)
                .roles(Set.of(studentRole))
                .build();
        when(userRepository.findByEmail("jane@example.com")).thenReturn(Optional.of(user));

        LoginRequest request = new LoginRequest("jane@example.com", "WrongPass999");

        assertThatThrownBy(() -> authService.login(request))
                .isInstanceOf(BadCredentialsException.class);
    }

    @Test
    void login_validCredentials_returnsAuthResponse() {
        Role studentRole = Role.builder().name(RoleName.STUDENT).build();
        User user = User.builder()
                .fullName("Jane Doe")
                .email("jane@example.com")
                .password(passwordEncoder.encode("CorrectPass123"))
                .enabled(true)
                .roles(Set.of(studentRole))
                .build();
        user.setId(5L);

        when(userRepository.findByEmail("jane@example.com")).thenReturn(Optional.of(user));
        when(jwtService.generateToken(user)).thenReturn("valid-jwt");
        when(jwtService.getExpirationMs()).thenReturn(3600000L);

        AuthResponse response = authService.login(new LoginRequest("jane@example.com", "CorrectPass123"));

        assertThat(response.token()).isEqualTo("valid-jwt");
        assertThat(response.tokenType()).isEqualTo("Bearer");
        assertThat(response.user().email()).isEqualTo("jane@example.com");
    }

    @Test
    void logout_validBearerToken_revokesTokenInDenylist() {
        Instant expiry = Instant.now().plusSeconds(300);
        when(jwtService.isTokenValid("some-jwt-token")).thenReturn(true);
        when(jwtService.extractExpiration("some-jwt-token")).thenReturn(expiry);

        authService.logout("Bearer some-jwt-token");

        verify(tokenDenylistService).revokeToken("some-jwt-token", expiry);
    }
}
