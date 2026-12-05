package com.educore.lms.enrollment;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.educore.lms.course.Course;
import com.educore.lms.course.CourseRepository;
import com.educore.lms.user.Role;
import com.educore.lms.user.RoleName;
import com.educore.lms.user.RoleRepository;
import com.educore.lms.user.User;
import com.educore.lms.user.UserRepository;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestConstructor(autowireMode = TestConstructor.AutowireMode.ALL)
class EnrollmentControllerIT {

    private static final String TEACHER_EMAIL = "enroll.teacher@test.educore.local";
    private static final String STUDENT_EMAIL = "enroll.student@test.educore.local";

    private final MockMvc mockMvc;
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final CourseRepository courseRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final PasswordEncoder passwordEncoder;

    private Course course;

    EnrollmentControllerIT(
            MockMvc mockMvc,
            UserRepository userRepository,
            RoleRepository roleRepository,
            CourseRepository courseRepository,
            EnrollmentRepository enrollmentRepository,
            PasswordEncoder passwordEncoder
    ) {
        this.mockMvc = mockMvc;
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.courseRepository = courseRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @BeforeEach
    void setUp() {
        Role teacherRole = roleRepository.findByName(RoleName.TEACHER)
                .orElseGet(() -> roleRepository.save(Role.builder().name(RoleName.TEACHER).build()));
        Role studentRole = roleRepository.findByName(RoleName.STUDENT)
                .orElseGet(() -> roleRepository.save(Role.builder().name(RoleName.STUDENT).build()));

        User teacher = userRepository.findByEmail(TEACHER_EMAIL)
                .orElseGet(() -> userRepository.save(User.builder()
                        .fullName("Enrollment Teacher")
                        .email(TEACHER_EMAIL)
                        .password(passwordEncoder.encode("Password123"))
                        .roles(Set.of(teacherRole))
                        .build()));

        User student = userRepository.findByEmail(STUDENT_EMAIL)
                .orElseGet(() -> userRepository.save(User.builder()
                        .fullName("Enrollment Student")
                        .email(STUDENT_EMAIL)
                        .password(passwordEncoder.encode("Password123"))
                        .roles(Set.of(studentRole))
                        .build()));

        course = courseRepository.findByCodeIgnoreCase("ENROLLIT101")
                .orElseGet(() -> courseRepository.save(Course.builder()
                        .code("ENROLLIT101")
                        .title("Enrollment Course")
                        .credit(3.0)
                        .published(true)
                        .teacher(teacher)
                        .build()));

        enrollmentRepository.findByStudentIdAndCourseId(student.getId(), course.getId())
                .ifPresent(enrollmentRepository::delete);
    }

    @Test
    @WithMockUser(username = STUDENT_EMAIL, roles = "STUDENT")
    void enroll_asStudent_returns201AndSecondEnrollReturns409() throws Exception {
        mockMvc.perform(post("/api/courses/{courseId}/enroll", course.getId()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.courseId").value(course.getId()))
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        mockMvc.perform(post("/api/courses/{courseId}/enroll", course.getId()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }
}
