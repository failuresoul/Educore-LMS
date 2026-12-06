package com.educore.lms.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.educore.lms.assignment.Assignment;
import com.educore.lms.assignment.AssignmentRepository;
import com.educore.lms.course.Course;
import com.educore.lms.course.CourseModule;
import com.educore.lms.course.CourseModuleRepository;
import com.educore.lms.course.CourseRepository;
import com.educore.lms.enrollment.Enrollment;
import com.educore.lms.enrollment.EnrollmentRepository;
import com.educore.lms.enrollment.EnrollmentStatus;
import com.educore.lms.material.Material;
import com.educore.lms.material.MaterialRepository;
import com.educore.lms.material.MaterialType;
import com.educore.lms.quiz.QuizRepository;
import com.educore.lms.submission.Submission;
import com.educore.lms.submission.SubmissionRepository;
import com.educore.lms.submission.SubmissionStatus;
import com.educore.lms.user.Role;
import com.educore.lms.user.RoleName;
import com.educore.lms.user.RoleRepository;
import com.educore.lms.user.User;
import com.educore.lms.user.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

/**
 * Boots the application with demo seeding enabled (own in-memory database and upload folder) and checks
 * that the demo semester is complete and that every kind of demo file can really be downloaded.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestConstructor(autowireMode = TestConstructor.AutowireMode.ALL)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class DemoDataSeederIT {

    private static final String DEMO_PASSWORD = "12345678";
    private static final String ADMIN_EMAIL = "admin@test.educore.local";
    private static final String ADMIN_PASSWORD = "test-admin-password";

    @TempDir
    static Path uploadDir;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("SEED_DEMO_DATA", () -> "true");
        registry.add("spring.datasource.url",
                () -> "jdbc:h2:mem:educore_demo_it;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE");
        registry.add("app.storage.type", () -> "local");
        registry.add("app.storage.local-dir", () -> uploadDir.toAbsolutePath().toString());
    }

    private final MockMvc mockMvc;
    private final ObjectMapper objectMapper;
    private final UserRepository userRepository;
    private final CourseRepository courseRepository;
    private final CourseModuleRepository courseModuleRepository;
    private final MaterialRepository materialRepository;
    private final AssignmentRepository assignmentRepository;
    private final SubmissionRepository submissionRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final QuizRepository quizRepository;
    private final RoleRepository roleRepository;
    private final DemoDataSeeder demoDataSeeder;

    DemoDataSeederIT(
            MockMvc mockMvc,
            ObjectMapper objectMapper,
            UserRepository userRepository,
            CourseRepository courseRepository,
            CourseModuleRepository courseModuleRepository,
            MaterialRepository materialRepository,
            AssignmentRepository assignmentRepository,
            SubmissionRepository submissionRepository,
            EnrollmentRepository enrollmentRepository,
            QuizRepository quizRepository,
            RoleRepository roleRepository,
            DemoDataSeeder demoDataSeeder
    ) {
        this.mockMvc = mockMvc;
        this.objectMapper = objectMapper;
        this.userRepository = userRepository;
        this.courseRepository = courseRepository;
        this.courseModuleRepository = courseModuleRepository;
        this.materialRepository = materialRepository;
        this.assignmentRepository = assignmentRepository;
        this.submissionRepository = submissionRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.quizRepository = quizRepository;
        this.roleRepository = roleRepository;
        this.demoDataSeeder = demoDataSeeder;
    }

    @Test
    @Order(1)
    @Transactional
    void seeder_createsRealisticSemester() {
        for (DemoDataSeeder.Person person : DemoDataSeeder.TEACHERS) {
            assertThat(userRepository.findByEmail(person.email())).isPresent();
        }
        for (DemoDataSeeder.Person person : DemoDataSeeder.STUDENTS) {
            assertThat(userRepository.findByEmail(person.email())).isPresent();
        }
        assertThat(userRepository.findByEmailEndingWithIgnoreCase(DemoDataSeeder.LEGACY_DEMO_DOMAIN)).isEmpty();

        for (DemoCatalog.CourseSeed seed : DemoCatalog.COURSES) {
            Course course = courseRepository.findByCodeIgnoreCase(seed.code()).orElseThrow();
            assertThat(course.isPublished()).isTrue();
            assertThat(courseModuleRepository.countByCourseId(course.getId())).isEqualTo(3);
            assertThat(enrollmentRepository.countByCourseIdAndStatus(course.getId(), EnrollmentStatus.ACTIVE)).isEqualTo(4L);
            assertThat(assignmentRepository.findByCourseIdOrderByDueAtAsc(course.getId())).hasSize(2);
            assertThat(quizRepository.findByCourseIdAndPublishedTrueOrderByCreatedAtDesc(course.getId())).hasSize(1);
            List<Submission> submissions = submissionRepository.findByAssignmentCourseId(course.getId());
            assertThat(submissions).anyMatch(s -> s.getStatus() == SubmissionStatus.GRADED);
            assertThat(submissions).anyMatch(s -> s.getStatus() == SubmissionStatus.SUBMITTED);
        }
    }

    @Test
    @Order(2)
    void demoAccounts_logInWithDemoPassword_andEveryDemoFileDownloads() throws Exception {
        String studentToken = login("shadik@gmail.com", DEMO_PASSWORD);
        String teacherToken = login("rafsan@gmail.com", DEMO_PASSWORD);

        Course os = courseRepository.findByCodeIgnoreCase("CSE 3201").orElseThrow();

        // Student downloads the attached brief of a published assignment
        Assignment withBrief = assignmentRepository.findByCourseIdAndPublishedTrueOrderByDueAtAsc(os.getId()).stream()
                .filter(a -> a.getStorageKey() != null)
                .findFirst()
                .orElseThrow();
        assertPdfDownload("/api/assignments/" + withBrief.getId() + "/attachment", studentToken);

        // Student downloads lecture notes
        Long fileMaterialId = firstFileMaterialId(os);
        assertPdfDownload("/api/materials/" + fileMaterialId + "/download", studentToken);

        // Teacher downloads a student's submission
        Submission submission = submissionRepository.findByAssignmentCourseId(os.getId()).getFirst();
        assertPdfDownload("/api/submissions/" + submission.getId() + "/download", teacherToken);
    }

    @Test
    @Order(3)
    void deletingCourseWithContent_andStudentWithActivity_succeeds() throws Exception {
        String teacherToken = login("adib@gmail.com", DEMO_PASSWORD);
        String adminToken = login(ADMIN_EMAIL, ADMIN_PASSWORD);

        Course db = courseRepository.findByCodeIgnoreCase("CSE 3207").orElseThrow();
        mockMvc.perform(delete("/api/courses/{id}", db.getId()).header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isNoContent());
        assertThat(courseRepository.findById(db.getId())).isEmpty();

        // A teacher who still owns courses cannot be deleted; a student with submissions and enrollments can
        User teacher = userRepository.findByEmail("rafsan@gmail.com").orElseThrow();
        mockMvc.perform(delete("/api/admin/users/{id}", teacher.getId()).header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest());

        User student = userRepository.findByEmail("wajih@gmail.com").orElseThrow();
        mockMvc.perform(delete("/api/admin/users/{id}", student.getId()).header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNoContent());
        assertThat(userRepository.findByEmail("wajih@gmail.com")).isEmpty();
    }

    @Test
    @Order(4)
    void rerun_removesLegacyPlaceholderDemoData() {
        Role teacherRole = roleRepository.findByName(RoleName.TEACHER).orElseThrow();
        Role studentRole = roleRepository.findByName(RoleName.STUDENT).orElseThrow();
        User legacyTeacher = userRepository.save(User.builder()
                .fullName("Demo Teacher 1").email("teacher1" + DemoDataSeeder.LEGACY_DEMO_DOMAIN)
                .password("x").enabled(true).roles(Set.of(teacherRole)).build());
        User legacyStudent = userRepository.save(User.builder()
                .fullName("Demo Student 1").email("student1" + DemoDataSeeder.LEGACY_DEMO_DOMAIN)
                .password("x").enabled(true).roles(Set.of(studentRole)).build());
        Course legacyCourse = courseRepository.save(Course.builder()
                .code("CSE 9999").title("Computer Science Topic 9").credit(3.0).published(true)
                .teacher(legacyTeacher).build());
        enrollmentRepository.save(Enrollment.builder().student(legacyStudent).course(legacyCourse)
                .enrolledAt(Instant.now()).status(EnrollmentStatus.ACTIVE).build());
        assignmentRepository.save(Assignment.builder().title("CSE 9999 Assignment 1").course(legacyCourse)
                .dueAt(Instant.now().plusSeconds(3600)).maxMarks(100.0).published(true).build());

        demoDataSeeder.run();

        assertThat(userRepository.findByEmailEndingWithIgnoreCase(DemoDataSeeder.LEGACY_DEMO_DOMAIN)).isEmpty();
        assertThat(courseRepository.findByCodeIgnoreCase("CSE 9999")).isEmpty();
        assertThat(userRepository.findByEmail("rafsan@gmail.com")).isPresent();
    }

    private Long firstFileMaterialId(Course course) {
        for (CourseModule module : courseModuleRepository.findByCourseIdOrderByPositionAsc(course.getId())) {
            for (Material material : materialRepository.findByModuleIdOrderByCreatedAtAsc(module.getId())) {
                if (material.getType() == MaterialType.FILE) {
                    return material.getId();
                }
            }
        }
        throw new AssertionError("No file material seeded for " + course.getCode());
    }

    private void assertPdfDownload(String url, String token) throws Exception {
        MvcResult result = mockMvc.perform(get(url).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        byte[] body = result.getResponse().getContentAsByteArray();
        assertThat(new String(body, 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");
        assertThat(result.getResponse().getHeader("Content-Disposition")).contains("attachment");
    }

    private String login(String email, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("email", email, "password", password))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("token").asText();
    }
}
