package com.educore.lms.assignment;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.educore.lms.course.Course;
import com.educore.lms.course.CourseRepository;
import com.educore.lms.enrollment.Enrollment;
import com.educore.lms.enrollment.EnrollmentRepository;
import com.educore.lms.enrollment.EnrollmentStatus;
import com.educore.lms.submission.GradeSubmissionRequest;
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
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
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
class AssignmentSubmissionIT {

    @TempDir
    static Path tempUploadDir;

    @DynamicPropertySource
    static void registerStorageProperties(DynamicPropertyRegistry registry) {
        registry.add("app.storage.type", () -> "local");
        registry.add("app.storage.local-dir", () -> tempUploadDir.toAbsolutePath().toString());
    }

    private static final String PASSWORD = "Password123!";
    private static final String TEACHER_EMAIL = "flow.teacher@test.educore.local";
    private static final String STUDENT_EMAIL = "flow.student@test.educore.local";

    private final MockMvc mockMvc;
    private final ObjectMapper objectMapper;
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final CourseRepository courseRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final PasswordEncoder passwordEncoder;

    private Course course;

    AssignmentSubmissionIT(
            MockMvc mockMvc,
            ObjectMapper objectMapper,
            UserRepository userRepository,
            RoleRepository roleRepository,
            CourseRepository courseRepository,
            EnrollmentRepository enrollmentRepository,
            PasswordEncoder passwordEncoder
    ) {
        this.mockMvc = mockMvc;
        this.objectMapper = objectMapper;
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
                        .fullName("Flow Teacher")
                        .email(TEACHER_EMAIL)
                        .password(passwordEncoder.encode(PASSWORD))
                        .roles(Set.of(teacherRole))
                        .build()));

        User student = userRepository.findByEmail(STUDENT_EMAIL)
                .orElseGet(() -> userRepository.save(User.builder()
                        .fullName("Flow Student")
                        .email(STUDENT_EMAIL)
                        .password(passwordEncoder.encode(PASSWORD))
                        .roles(Set.of(studentRole))
                        .build()));

        course = courseRepository.findByCodeIgnoreCase("FLOWIT101")
                .orElseGet(() -> courseRepository.save(Course.builder()
                        .code("FLOWIT101")
                        .title("End-to-End Course")
                        .credit(3.0)
                        .published(true)
                        .teacher(teacher)
                        .build()));

        if (enrollmentRepository.findByStudentIdAndCourseId(student.getId(), course.getId()).isEmpty()) {
            enrollmentRepository.save(Enrollment.builder()
                    .student(student)
                    .course(course)
                    .enrolledAt(Instant.now())
                    .status(EnrollmentStatus.ACTIVE)
                    .build());
        }
    }

    @Test
    void fullFlow_createPublishSubmitGradeAndView_succeeds() throws Exception {
        String teacherToken = loginAndGetToken(TEACHER_EMAIL);
        String studentToken = loginAndGetToken(STUDENT_EMAIL);

        // 1. Teacher creates assignment
        AssignmentRequest createReq = new AssignmentRequest(
                "Final Project",
                "Submit your design document",
                Instant.now().plus(5, ChronoUnit.DAYS),
                100.0,
                true,
                10.0
        );
        MvcResult createResult = mockMvc.perform(post("/api/courses/{courseId}/assignments", course.getId())
                        .header("Authorization", "Bearer " + teacherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isCreated())
                .andReturn();
        long assignmentId = objectMapper.readTree(createResult.getResponse().getContentAsString()).get("id").asLong();

        // 2. Teacher publishes assignment
        mockMvc.perform(patch("/api/assignments/{id}/publish", assignmentId)
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.published").value(true));

        // 3. Student submits file
        MockMultipartFile submissionFile = new MockMultipartFile(
                "file",
                "solution.pdf",
                MediaType.APPLICATION_PDF_VALUE,
                "student-work".getBytes(StandardCharsets.UTF_8)
        );
        MvcResult submitResult = mockMvc.perform(multipart("/api/assignments/{id}/submissions", assignmentId)
                        .file(submissionFile)
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("SUBMITTED"))
                .andReturn();
        long submissionId = objectMapper.readTree(submitResult.getResponse().getContentAsString()).get("id").asLong();

        // 4. Teacher grades submission
        GradeSubmissionRequest gradeReq = new GradeSubmissionRequest(85.0, "Well structured!");
        mockMvc.perform(patch("/api/submissions/{id}/grade", submissionId)
                        .header("Authorization", "Bearer " + teacherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(gradeReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("GRADED"))
                .andExpect(jsonPath("$.finalMarks").value(85.0))
                .andExpect(jsonPath("$.letterGrade").value("A+"));

        // 5. Student sees marks and letter grade
        mockMvc.perform(get("/api/assignments/{id}/submissions", assignmentId)
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].marksObtained").value(85.0))
                .andExpect(jsonPath("$[0].finalMarks").value(85.0))
                .andExpect(jsonPath("$[0].letterGrade").value("A+"))
                .andExpect(jsonPath("$[0].feedback").value("Well structured!"));
    }

    @Test
    void attachment_uploadedByTeacher_isDownloadableByEnrolledStudentOnlyAfterPublish() throws Exception {
        String teacherToken = loginAndGetToken(TEACHER_EMAIL);
        String studentToken = loginAndGetToken(STUDENT_EMAIL);
        byte[] briefBytes = "assignment-brief".getBytes(StandardCharsets.UTF_8);

        // 1. Teacher creates an assignment with an attached file (multipart)
        AssignmentRequest createReq = new AssignmentRequest(
                "Lab With Brief", "Read the attached brief", Instant.now().plus(3, ChronoUnit.DAYS), 20.0, false, 0.0);
        MockMultipartFile assignmentPart = new MockMultipartFile(
                "assignment", "", MediaType.APPLICATION_JSON_VALUE, objectMapper.writeValueAsBytes(createReq));
        MockMultipartFile filePart = new MockMultipartFile(
                "file", "lab brief.pdf", MediaType.APPLICATION_PDF_VALUE, briefBytes);
        MvcResult createResult = mockMvc.perform(multipart("/api/courses/{courseId}/assignments", course.getId())
                        .file(assignmentPart)
                        .file(filePart)
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.attachmentFileName").value("lab brief.pdf"))
                .andReturn();
        JsonNode created = objectMapper.readTree(createResult.getResponse().getContentAsString());
        long assignmentId = created.get("id").asLong();
        String attachmentUrl = created.get("attachmentUrl").asText();
        org.assertj.core.api.Assertions.assertThat(attachmentUrl)
                .isEqualTo("/api/assignments/" + assignmentId + "/attachment");

        // 2. Student cannot download it while the assignment is still a draft
        mockMvc.perform(get(attachmentUrl).header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isForbidden());

        // 3. Teacher publishes
        mockMvc.perform(patch("/api/assignments/{id}/publish", assignmentId)
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isOk());

        // 4. Student sees the attachment in the course list and downloads the exact file
        mockMvc.perform(get("/api/courses/{courseId}/assignments", course.getId())
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == " + assignmentId + ")].attachmentFileName").value("lab brief.pdf"));

        MvcResult download = mockMvc.perform(get(attachmentUrl).header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                        .string("Content-Disposition", org.hamcrest.Matchers.containsString("attachment")))
                .andReturn();
        org.assertj.core.api.Assertions.assertThat(download.getResponse().getContentAsByteArray())
                .isEqualTo(briefBytes);

        // 5. Anonymous requests are rejected
        mockMvc.perform(get(attachmentUrl)).andExpect(status().isUnauthorized());
    }

    private String loginAndGetToken(String email) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("email", email, "password", PASSWORD))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        return json.get("token").asText();
    }
}
