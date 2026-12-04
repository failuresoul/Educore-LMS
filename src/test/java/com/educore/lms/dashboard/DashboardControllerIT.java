package com.educore.lms.dashboard;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.educore.lms.course.Course;
import com.educore.lms.course.CourseRepository;
import com.educore.lms.enrollment.Enrollment;
import com.educore.lms.enrollment.EnrollmentRepository;
import com.educore.lms.enrollment.EnrollmentStatus;
import com.educore.lms.user.Role;
import com.educore.lms.user.RoleName;
import com.educore.lms.user.RoleRepository;
import com.educore.lms.user.User;
import com.educore.lms.user.UserRepository;
import java.time.Instant;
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
class DashboardControllerIT {

    private static final String ADMIN_EMAIL = "dash.admin@test.educore.local";
    private static final String TEACHER_EMAIL = "dash.teacher@test.educore.local";
    private static final String STUDENT_EMAIL = "dash.student@test.educore.local";

    private final MockMvc mockMvc;
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final CourseRepository courseRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final PasswordEncoder passwordEncoder;

    DashboardControllerIT(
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
        Role adminRole = roleRepository.findByName(RoleName.ADMIN).orElseThrow();
        Role teacherRole = roleRepository.findByName(RoleName.TEACHER).orElseThrow();
        Role studentRole = roleRepository.findByName(RoleName.STUDENT).orElseThrow();

        userRepository.findByEmail(ADMIN_EMAIL).orElseGet(() -> userRepository.save(User.builder()
                .fullName("Dashboard Admin")
                .email(ADMIN_EMAIL)
                .password(passwordEncoder.encode("SecretPass123"))
                .enabled(true)
                .roles(Set.of(adminRole, teacherRole))
                .build()));

        User teacher = userRepository.findByEmail(TEACHER_EMAIL).orElseGet(() -> userRepository.save(User.builder()
                .fullName("Dashboard Teacher")
                .email(TEACHER_EMAIL)
                .password(passwordEncoder.encode("SecretPass123"))
                .enabled(true)
                .roles(Set.of(teacherRole))
                .build()));

        User student = userRepository.findByEmail(STUDENT_EMAIL).orElseGet(() -> userRepository.save(User.builder()
                .fullName("Dashboard Student")
                .email(STUDENT_EMAIL)
                .password(passwordEncoder.encode("SecretPass123"))
                .enabled(true)
                .roles(Set.of(studentRole))
                .build()));

        Course course = courseRepository.findByCodeIgnoreCase("DASH101").orElseGet(() -> courseRepository.save(
                Course.builder()
                        .code("DASH101")
                        .title("Dashboard Design 101")
                        .description("Sample course for dashboard integration test")
                        .credit(3.0)
                        .published(true)
                        .teacher(teacher)
                        .build()
        ));

        enrollmentRepository.findByStudentIdAndCourseId(student.getId(), course.getId())
                .orElseGet(() -> enrollmentRepository.save(Enrollment.builder()
                        .student(student)
                        .course(course)
                        .enrolledAt(Instant.now())
                        .status(EnrollmentStatus.ACTIVE)
                        .build()));
    }

    @Test
    @WithMockUser(username = ADMIN_EMAIL, roles = {"ADMIN", "TEACHER"})
    void getMyDashboard_asAdmin_returns200WithAdminShape() throws Exception {
        mockMvc.perform(get("/api/dashboard/me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ADMIN"))
                .andExpect(jsonPath("$.fullName").value("Dashboard Admin"))
                .andExpect(jsonPath("$.totalUsers").isNumber())
                .andExpect(jsonPath("$.usersByRole.ADMIN").isNumber())
                .andExpect(jsonPath("$.usersByRole.TEACHER").isNumber())
                .andExpect(jsonPath("$.usersByRole.STUDENT").isNumber())
                .andExpect(jsonPath("$.totalCourses").isNumber())
                .andExpect(jsonPath("$.totalEnrollments").isNumber())
                .andExpect(jsonPath("$.latestUsers").isArray());
    }

    @Test
    @WithMockUser(username = TEACHER_EMAIL, roles = "TEACHER")
    void getMyDashboard_asTeacher_returns200WithTeacherShape() throws Exception {
        mockMvc.perform(get("/api/dashboard/me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("TEACHER"))
                .andExpect(jsonPath("$.fullName").value("Dashboard Teacher"))
                .andExpect(jsonPath("$.totalCourses").value(1))
                .andExpect(jsonPath("$.totalEnrolledStudents").value(1))
                .andExpect(jsonPath("$.pendingSubmissionsToGrade").value(0))
                .andExpect(jsonPath("$.courses[0].code").value("DASH101"))
                .andExpect(jsonPath("$.courses[0].enrolledStudents").value(1));
    }

    @Test
    @WithMockUser(username = STUDENT_EMAIL, roles = "STUDENT")
    void getMyDashboard_asStudent_returns200WithStudentShape() throws Exception {
        mockMvc.perform(get("/api/dashboard/me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("STUDENT"))
                .andExpect(jsonPath("$.fullName").value("Dashboard Student"))
                .andExpect(jsonPath("$.enrolledCourseCount").value(1))
                .andExpect(jsonPath("$.enrolledCourses[0].code").value("DASH101"))
                .andExpect(jsonPath("$.upcomingDeadlines").isArray())
                .andExpect(jsonPath("$.overallGrade.letterGrade").value("N/A"));
    }

    @Test
    void getMyDashboard_withoutToken_returns401() throws Exception {
        mockMvc.perform(get("/api/dashboard/me"))
                .andExpect(status().isUnauthorized());
    }
}
