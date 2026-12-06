package com.educore.lms.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.educore.lms.common.exception.BadRequestException;
import com.educore.lms.common.exception.ConflictException;
import com.educore.lms.user.Role;
import com.educore.lms.user.RoleName;
import com.educore.lms.user.RoleRepository;
import com.educore.lms.user.User;
import com.educore.lms.user.UserRepository;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class AdminUserServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private RoleRepository roleRepository;

    private PasswordEncoder passwordEncoder;
    private UserMapper userMapper;

    @Mock
    private UserContentCleaner userContentCleaner;
    private AdminUserService adminUserService;

    @BeforeEach
    void setUp() {
        passwordEncoder = new BCryptPasswordEncoder(4);
        userMapper = new UserMapper();
        adminUserService = new AdminUserService(
                userRepository,
                roleRepository,
                passwordEncoder,
                userMapper,
                userContentCleaner
        );
    }

    @Test
    void createUser_validRequest_encodesPasswordAndReturnsUserResponse() {
        CreateUserRequest request = new CreateUserRequest(
                "Dr. Alan Turing",
                "Alan.Turing@educore.edu",
                "StrongPass123",
                Set.of(RoleName.TEACHER)
        );
        Role teacherRole = Role.builder().name(RoleName.TEACHER).build();
        teacherRole.setId(2L);

        when(userRepository.existsByEmail("alan.turing@educore.edu")).thenReturn(false);
        when(roleRepository.findByName(RoleName.TEACHER)).thenReturn(Optional.of(teacherRole));
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> {
            User saved = invocation.getArgument(0);
            saved.setId(10L);
            return saved;
        });

        UserResponse response = adminUserService.createUser(request);

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(userCaptor.capture());
        User persisted = userCaptor.getValue();

        assertThat(persisted.getPassword()).isNotEqualTo("StrongPass123");
        assertThat(passwordEncoder.matches("StrongPass123", persisted.getPassword())).isTrue();
        assertThat(response.id()).isEqualTo(10L);
        assertThat(response.fullName()).isEqualTo("Dr. Alan Turing");
        assertThat(response.email()).isEqualTo("alan.turing@educore.edu");
        assertThat(response.enabled()).isTrue();
        assertThat(response.roles()).containsExactly("TEACHER");
    }

    @Test
    void createUser_duplicateEmail_throwsConflictException() {
        CreateUserRequest request = new CreateUserRequest(
                "Duplicate User",
                "existing@educore.edu",
                "StrongPass123",
                Set.of(RoleName.STUDENT)
        );
        when(userRepository.existsByEmail("existing@educore.edu")).thenReturn(true);

        assertThatThrownBy(() -> adminUserService.createUser(request))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("existing@educore.edu");

        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void updateUserStatus_disableUser_setsEnabledFalse() {
        Role studentRole = Role.builder().name(RoleName.STUDENT).build();
        User user = User.builder()
                .fullName("Jane Student")
                .email("jane@educore.edu")
                .password("encoded")
                .enabled(true)
                .roles(new HashSet<>(Set.of(studentRole)))
                .build();
        user.setId(15L);

        when(userRepository.findById(15L)).thenReturn(Optional.of(user));
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        UserResponse response = adminUserService.updateUserStatus(
                15L, new UpdateUserStatusRequest(false), "admin@educore.edu");

        assertThat(response.enabled()).isFalse();
        assertThat(user.isEnabled()).isFalse();
        verify(userRepository).save(user);
    }

    @Test
    void updateUserRoles_validRoles_updatesUserRoles() {
        Role studentRole = Role.builder().name(RoleName.STUDENT).build();
        Role teacherRole = Role.builder().name(RoleName.TEACHER).build();
        Role adminRole = Role.builder().name(RoleName.ADMIN).build();

        User user = User.builder()
                .fullName("Alex Member")
                .email("alex@educore.edu")
                .password("encoded")
                .enabled(true)
                .roles(new HashSet<>(Set.of(studentRole)))
                .build();
        user.setId(22L);

        when(userRepository.findById(22L)).thenReturn(Optional.of(user));
        when(roleRepository.findByName(RoleName.TEACHER)).thenReturn(Optional.of(teacherRole));
        when(roleRepository.findByName(RoleName.ADMIN)).thenReturn(Optional.of(adminRole));
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        UserResponse response = adminUserService.updateUserRoles(
                22L,
                new UpdateUserRolesRequest(Set.of(RoleName.TEACHER, RoleName.ADMIN)),
                "admin@educore.edu"
        );

        assertThat(response.roles()).containsExactly("ADMIN", "TEACHER");
        verify(userRepository).save(user);
    }

    @Test
    void deleteUser_actingAdminDeletesSelf_throwsBadRequestException() {
        Role adminRole = Role.builder().name(RoleName.ADMIN).build();
        User admin = User.builder()
                .fullName("System Admin")
                .email("admin@educore.edu")
                .password("encoded")
                .enabled(true)
                .roles(new HashSet<>(Set.of(adminRole)))
                .build();
        admin.setId(1L);

        when(userRepository.findById(1L)).thenReturn(Optional.of(admin));

        assertThatThrownBy(() -> adminUserService.deleteUser(1L, "ADMIN@educore.edu"))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("own account");

        verify(userRepository, never()).delete(any(User.class));
    }

    @Test
    void updateUserStatus_actingAdminDisablesSelf_throwsBadRequestException() {
        User admin = selfAdmin();
        when(userRepository.findById(1L)).thenReturn(Optional.of(admin));

        assertThatThrownBy(() -> adminUserService.updateUserStatus(
                1L, new UpdateUserStatusRequest(false), "admin@educore.edu"))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("cannot disable their own account");

        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void updateUserRoles_actingAdminRemovesOwnAdminRole_throwsBadRequestException() {
        User admin = selfAdmin();
        when(userRepository.findById(1L)).thenReturn(Optional.of(admin));

        assertThatThrownBy(() -> adminUserService.updateUserRoles(
                1L, new UpdateUserRolesRequest(Set.of(RoleName.TEACHER)), "admin@educore.edu"))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("cannot remove their own ADMIN role");

        verify(userRepository, never()).save(any(User.class));
    }

    private User selfAdmin() {
        User admin = User.builder()
                .fullName("System Admin")
                .email("admin@educore.edu")
                .password("encoded")
                .enabled(true)
                .roles(new HashSet<>(Set.of(Role.builder().name(RoleName.ADMIN).build())))
                .build();
        admin.setId(1L);
        return admin;
    }
}
