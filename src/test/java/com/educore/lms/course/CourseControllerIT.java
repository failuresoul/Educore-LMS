package com.educore.lms.course;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.educore.lms.user.Role;
import com.educore.lms.user.RoleName;
import com.educore.lms.user.RoleRepository;
import com.educore.lms.user.User;
import com.educore.lms.user.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestConstructor(autowireMode = TestConstructor.AutowireMode.ALL)
class CourseControllerIT {

    private static final String OWNER_EMAIL = "course.owner@test.educore.local";
    private static final String OTHER_TEACHER_EMAIL = "course.other@test.educore.local";
    private static final String STUDENT_EMAIL = "course.student@test.educore.local";

    private final MockMvc mockMvc;
    private final ObjectMapper objectMapper;
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final CourseRepository courseRepository;
    private final PasswordEncoder passwordEncoder;

    private Course existingCourse;

    CourseControllerIT(
            MockMvc mockMvc,
            ObjectMapper objectMapper,
            UserRepository userRepository,
            RoleRepository roleRepository,
            CourseRepository courseRepository,
            PasswordEncoder passwordEncoder
    ) {
        this.mockMvc = mockMvc;
        this.objectMapper = objectMapper;
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.courseRepository = courseRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @BeforeEach
    void setUp() {
        Role teacherRole = roleRepository.findByName(RoleName.TEACHER)
                .orElseGet(() -> roleRepository.save(Role.builder().name(RoleName.TEACHER).build()));
        Role studentRole = roleRepository.findByName(RoleName.STUDENT)
                .orElseGet(() -> roleRepository.save(Role.builder().name(RoleName.STUDENT).build()));

        User owner = userRepository.findByEmail(OWNER_EMAIL)
                .orElseGet(() -> userRepository.save(User.builder()
                        .fullName("Course Owner")
                        .email(OWNER_EMAIL)
                        .password(passwordEncoder.encode("Password123"))
                        .roles(Set.of(teacherRole))
                        .build()));

        userRepository.findByEmail(OTHER_TEACHER_EMAIL)
                .orElseGet(() -> userRepository.save(User.builder()
                        .fullName("Other Teacher")
                        .email(OTHER_TEACHER_EMAIL)
                        .password(passwordEncoder.encode("Password123"))
                        .roles(Set.of(teacherRole))
                        .build()));

        userRepository.findByEmail(STUDENT_EMAIL)
                .orElseGet(() -> userRepository.save(User.builder()
                        .fullName("Course Student")
                        .email(STUDENT_EMAIL)
                        .password(passwordEncoder.encode("Password123"))
                        .roles(Set.of(studentRole))
                        .build()));

        existingCourse = courseRepository.findByCodeIgnoreCase("COURSEIT101")
                .orElseGet(() -> courseRepository.save(Course.builder()
                        .code("COURSEIT101")
                        .title("Initial Course")
                        .credit(3.0)
                        .published(true)
                        .teacher(owner)
                        .build()));
    }

    @Test
    @WithMockUser(username = OWNER_EMAIL, roles = "TEACHER")
    void createCourse_asTeacher_returns201WithLocation() throws Exception {
        CourseRequest request = new CourseRequest(
                "COURSEIT202", "Software Architecture", "Patterns and design", 3.0, true);

        mockMvc.perform(post("/api/courses")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", containsString("/api/courses/")))
                .andExpect(jsonPath("$.code").value("COURSEIT202"))
                .andExpect(jsonPath("$.title").value("Software Architecture"));
    }

    @Test
    @WithMockUser(username = STUDENT_EMAIL, roles = "STUDENT")
    void createCourse_asStudent_returns403() throws Exception {
        CourseRequest request = new CourseRequest(
                "COURSEIT303", "Blocked Course", "Not allowed", 3.0, true);

        mockMvc.perform(post("/api/courses")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = OTHER_TEACHER_EMAIL, roles = "TEACHER")
    void updateCourse_byAnotherTeacher_returns403() throws Exception {
        CourseRequest request = new CourseRequest(
                "COURSEIT101", "Hijacked Title", "Should fail", 3.0, true);

        mockMvc.perform(put("/api/courses/{id}", existingCourse.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = OWNER_EMAIL, roles = "TEACHER")
    void getCourse_unknownId_returns404WithApiError() throws Exception {
        mockMvc.perform(get("/api/courses/{id}", 999999L))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").exists())
                .andExpect(jsonPath("$.message").exists())
                .andExpect(jsonPath("$.path").value("/api/courses/999999"));
    }
}
