package com.educore.lms.material;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.educore.lms.course.Course;
import com.educore.lms.course.CourseModule;
import com.educore.lms.course.CourseModuleRepository;
import com.educore.lms.course.CourseRepository;
import com.educore.lms.enrollment.Enrollment;
import com.educore.lms.enrollment.EnrollmentRepository;
import com.educore.lms.enrollment.EnrollmentStatus;
import com.educore.lms.user.Role;
import com.educore.lms.user.RoleName;
import com.educore.lms.user.RoleRepository;
import com.educore.lms.user.User;
import com.educore.lms.user.UserRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestConstructor(autowireMode = TestConstructor.AutowireMode.ALL)
class MaterialControllerIT {

    @TempDir
    static Path tempUploadDir;

    @DynamicPropertySource
    static void registerStorageProperties(DynamicPropertyRegistry registry) {
        registry.add("app.storage.type", () -> "local");
        registry.add("app.storage.local-dir", () -> tempUploadDir.toAbsolutePath().toString());
    }

    private static final String TEACHER_EMAIL = "mat.teacher@test.educore.local";
    private static final String ENROLLED_STUDENT_EMAIL = "mat.enrolled@test.educore.local";
    private static final String OTHER_STUDENT_EMAIL = "mat.other@test.educore.local";

    private final MockMvc mockMvc;
    private final ObjectMapper objectMapper;
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final CourseRepository courseRepository;
    private final CourseModuleRepository courseModuleRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final MaterialRepository materialRepository;
    private final PasswordEncoder passwordEncoder;

    private CourseModule module;
    private User teacher;

    MaterialControllerIT(
            MockMvc mockMvc,
            ObjectMapper objectMapper,
            UserRepository userRepository,
            RoleRepository roleRepository,
            CourseRepository courseRepository,
            CourseModuleRepository courseModuleRepository,
            EnrollmentRepository enrollmentRepository,
            MaterialRepository materialRepository,
            PasswordEncoder passwordEncoder
    ) {
        this.mockMvc = mockMvc;
        this.objectMapper = objectMapper;
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.courseRepository = courseRepository;
        this.courseModuleRepository = courseModuleRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.materialRepository = materialRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @BeforeEach
    void setUp() {
        Role teacherRole = roleRepository.findByName(RoleName.TEACHER)
                .orElseGet(() -> roleRepository.save(Role.builder().name(RoleName.TEACHER).build()));
        Role studentRole = roleRepository.findByName(RoleName.STUDENT)
                .orElseGet(() -> roleRepository.save(Role.builder().name(RoleName.STUDENT).build()));

        teacher = userRepository.findByEmail(TEACHER_EMAIL)
                .orElseGet(() -> userRepository.save(User.builder()
                        .fullName("Material Teacher")
                        .email(TEACHER_EMAIL)
                        .password(passwordEncoder.encode("Password123"))
                        .roles(Set.of(teacherRole))
                        .build()));

        User enrolledStudent = userRepository.findByEmail(ENROLLED_STUDENT_EMAIL)
                .orElseGet(() -> userRepository.save(User.builder()
                        .fullName("Enrolled Student")
                        .email(ENROLLED_STUDENT_EMAIL)
                        .password(passwordEncoder.encode("Password123"))
                        .roles(Set.of(studentRole))
                        .build()));

        userRepository.findByEmail(OTHER_STUDENT_EMAIL)
                .orElseGet(() -> userRepository.save(User.builder()
                        .fullName("Other Student")
                        .email(OTHER_STUDENT_EMAIL)
                        .password(passwordEncoder.encode("Password123"))
                        .roles(Set.of(studentRole))
                        .build()));

        Course course = courseRepository.findByCodeIgnoreCase("MATIT101")
                .orElseGet(() -> courseRepository.save(Course.builder()
                        .code("MATIT101")
                        .title("Material Course")
                        .credit(3.0)
                        .published(true)
                        .teacher(teacher)
                        .build()));

        module = courseModuleRepository.findByCourseIdOrderByPositionAsc(course.getId()).stream()
                .findFirst()
                .orElseGet(() -> courseModuleRepository.save(CourseModule.builder()
                        .title("Week 1")
                        .position(1)
                        .course(course)
                        .build()));

        if (enrollmentRepository.findByStudentIdAndCourseId(enrolledStudent.getId(), course.getId()).isEmpty()) {
            enrollmentRepository.save(Enrollment.builder()
                    .student(enrolledStudent)
                    .course(course)
                    .enrolledAt(Instant.now())
                    .status(EnrollmentStatus.ACTIVE)
                    .build());
        }
    }

    @Test
    @WithMockUser(username = TEACHER_EMAIL, roles = "TEACHER")
    void uploadMaterial_asOwnerTeacher_returns201() throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "lecture1.pdf",
                MediaType.APPLICATION_PDF_VALUE,
                "lecture-pdf-bytes".getBytes(StandardCharsets.UTF_8)
        );

        mockMvc.perform(multipart("/api/modules/{moduleId}/materials", module.getId())
                        .file(file)
                        .param("title", "Lecture 1 Slides")
                        .param("description", "Introduction"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", containsString("/api/materials/")))
                .andExpect(jsonPath("$.title").value("Lecture 1 Slides"))
                .andExpect(jsonPath("$.fileType.extension").value("pdf"));
    }

    @Test
    @WithMockUser(username = OTHER_STUDENT_EMAIL, roles = "STUDENT")
    void downloadMaterial_asNonEnrolledStudent_returns403() throws Exception {
        Long materialId = uploadSampleMaterial();

        mockMvc.perform(get("/api/materials/{id}/download", materialId))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = ENROLLED_STUDENT_EMAIL, roles = "STUDENT")
    void downloadMaterial_asEnrolledStudent_returns200WithContentDisposition() throws Exception {
        Long materialId = uploadSampleMaterial();

        mockMvc.perform(get("/api/materials/{id}/download", materialId))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, containsString("attachment")))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, containsString("notes.txt")));
    }

    private Long uploadSampleMaterial() throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "notes.txt",
                MediaType.TEXT_PLAIN_VALUE,
                "hello material".getBytes(StandardCharsets.UTF_8)
        );
        MvcResult result = mockMvc.perform(multipart("/api/modules/{moduleId}/materials", module.getId())
                        .file(file)
                        .param("title", "Notes")
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user(TEACHER_EMAIL).roles("TEACHER")))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        return json.get("id").asLong();
    }
}
