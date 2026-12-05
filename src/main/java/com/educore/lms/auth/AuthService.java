package com.educore.lms.auth;

import com.educore.lms.common.exception.BadRequestException;
import com.educore.lms.common.exception.ConflictException;
import com.educore.lms.common.exception.ForbiddenOperationException;
import com.educore.lms.common.exception.ResourceNotFoundException;
import com.educore.lms.security.JwtService;
import com.educore.lms.security.TokenDenylistService;
import com.educore.lms.user.Role;
import com.educore.lms.user.RoleName;
import com.educore.lms.user.RoleRepository;
import com.educore.lms.user.User;
import com.educore.lms.user.UserRepository;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Instant;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AuthService {

    private static final String BEARER_PREFIX = "Bearer ";

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final TokenDenylistService tokenDenylistService;
    private final AuthMapper authMapper;
    private final MeterRegistry meterRegistry;

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        if (request.role() == RoleName.ADMIN) {
            throw new BadRequestException("Self-registration as ADMIN is not allowed");
        }

        String normalizedEmail = request.email().trim().toLowerCase();
        if (userRepository.existsByEmail(normalizedEmail)) {
            throw new ConflictException("An account with this email already exists");
        }

        Role role = roleRepository.findByName(request.role())
                .orElseThrow(() -> new ResourceNotFoundException("Role not found: " + request.role()));

        User user = User.builder()
                .fullName(request.fullName().trim())
                .email(normalizedEmail)
                .password(passwordEncoder.encode(request.password()))
                .enabled(true)
                .roles(Set.of(role))
                .build();

        User savedUser = userRepository.save(user);
        String token = jwtService.generateToken(savedUser);
        return authMapper.toAuthResponse(token, jwtService.getExpirationMs(), savedUser);
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase();
        User user = userRepository.findByEmail(normalizedEmail).orElse(null);
        if (user == null) {
            meterRegistry.counter("educore.logins.failed").increment();
            throw new BadCredentialsException("Invalid email or password");
        }

        if (!user.isEnabled()) {
            meterRegistry.counter("educore.logins.failed").increment();
            throw new ForbiddenOperationException("User account is disabled");
        }

        if (!passwordEncoder.matches(request.password(), user.getPassword())) {
            meterRegistry.counter("educore.logins.failed").increment();
            throw new BadCredentialsException("Invalid email or password");
        }

        meterRegistry.counter("educore.logins.success").increment();
        String token = jwtService.generateToken(user);
        return authMapper.toAuthResponse(token, jwtService.getExpirationMs(), user);
    }

    public void logout(String authorizationHeader) {
        if (authorizationHeader == null || !authorizationHeader.startsWith(BEARER_PREFIX)) {
            return;
        }
        String token = authorizationHeader.substring(BEARER_PREFIX.length()).trim();
        if (!token.isEmpty() && jwtService.isTokenValid(token)) {
            Instant expiration = jwtService.extractExpiration(token);
            tokenDenylistService.revokeToken(token, expiration);
        }
    }

    @Transactional(readOnly = true)
    public UserSummaryResponse getCurrentUser(String email) {
        String normalizedEmail = email.trim().toLowerCase();
        User user = userRepository.findByEmail(normalizedEmail)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        return authMapper.toUserSummary(user);
    }
}
