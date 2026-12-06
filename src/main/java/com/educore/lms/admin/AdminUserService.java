package com.educore.lms.admin;

import com.educore.lms.common.exception.BadRequestException;
import com.educore.lms.common.exception.ConflictException;
import com.educore.lms.common.exception.ResourceNotFoundException;
import com.educore.lms.user.Role;
import com.educore.lms.user.RoleName;
import com.educore.lms.user.RoleRepository;
import com.educore.lms.user.User;
import com.educore.lms.user.UserRepository;
import java.util.HashSet;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AdminUserService {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final UserMapper userMapper;
    private final UserContentCleaner userContentCleaner;

    @Transactional(readOnly = true)
    public Page<UserResponse> listUsers(RoleName role, String search, Pageable pageable) {
        String searchPattern = (search == null || search.isBlank())
                ? null
                : "%" + search.trim().toLowerCase() + "%";
        return userRepository.findAllFiltered(role, searchPattern, pageable)
                .map(userMapper::toResponse);
    }

    @Transactional(readOnly = true)
    public UserResponse getUser(Long id) {
        User user = findUserOrThrow(id);
        return userMapper.toResponse(user);
    }

    @Transactional
    public UserResponse createUser(CreateUserRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase();
        if (userRepository.existsByEmail(normalizedEmail)) {
            throw new ConflictException("User already exists with email: " + normalizedEmail);
        }

        Set<Role> resolvedRoles = resolveRoles(request.roles());
        User user = User.builder()
                .fullName(request.fullName().trim())
                .email(normalizedEmail)
                .password(passwordEncoder.encode(request.password()))
                .enabled(true)
                .roles(resolvedRoles)
                .build();

        return userMapper.toResponse(userRepository.save(user));
    }

    @Transactional
    public UserResponse updateUser(Long id, UpdateUserRequest request) {
        User user = findUserOrThrow(id);
        String normalizedEmail = request.email().trim().toLowerCase();
        if (!user.getEmail().equalsIgnoreCase(normalizedEmail)
                && userRepository.existsByEmail(normalizedEmail)) {
            throw new ConflictException("User already exists with email: " + normalizedEmail);
        }

        user.setFullName(request.fullName().trim());
        user.setEmail(normalizedEmail);
        return userMapper.toResponse(userRepository.save(user));
    }

    @Transactional
    public UserResponse updateUserRoles(Long id, UpdateUserRolesRequest request, String actingAdminEmail) {
        User user = findUserOrThrow(id);
        if (isSelf(user, actingAdminEmail)
                && (request.roles() == null || !request.roles().contains(RoleName.ADMIN))) {
            throw new BadRequestException("An administrator cannot remove their own ADMIN role");
        }
        user.setRoles(resolveRoles(request.roles()));
        return userMapper.toResponse(userRepository.save(user));
    }

    @Transactional
    public UserResponse updateUserStatus(Long id, UpdateUserStatusRequest request, String actingAdminEmail) {
        User user = findUserOrThrow(id);
        if (isSelf(user, actingAdminEmail) && Boolean.FALSE.equals(request.enabled())) {
            throw new BadRequestException("An administrator cannot disable their own account");
        }
        user.setEnabled(request.enabled());
        return userMapper.toResponse(userRepository.save(user));
    }

    @Transactional
    public void deleteUser(Long id, String actingAdminEmail) {
        User user = findUserOrThrow(id);
        if (isSelf(user, actingAdminEmail)) {
            throw new BadRequestException("An administrator cannot delete their own account");
        }
        userContentCleaner.deleteUser(user);
    }

    private boolean isSelf(User user, String actingAdminEmail) {
        return actingAdminEmail != null && user.getEmail().equalsIgnoreCase(actingAdminEmail.trim());
    }

    private User findUserOrThrow(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + id));
    }

    private Set<Role> resolveRoles(Set<RoleName> roleNames) {
        Set<Role> resolved = new HashSet<>();
        for (RoleName roleName : roleNames) {
            Role role = roleRepository.findByName(roleName)
                    .orElseThrow(() -> new ResourceNotFoundException("Role not found: " + roleName));
            resolved.add(role);
        }
        return resolved;
    }
}
