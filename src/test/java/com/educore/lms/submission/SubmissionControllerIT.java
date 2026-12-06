package com.educore.lms.submission;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.educore.lms.assignment.Assignment;
import com.educore.lms.assignment.AssignmentRepository;
import com.educore.lms.course.Course;
import com.educore.lms.course.CourseRepository;
import com.educore.lms.enrollment.Enrollment;
import com.educore.lms.enrollment.EnrollmentRepository;
import com.educore.lms.enrollment.EnrollmentStatus;
import com.educore.lms.notification.AppNotificationRepository;
import com.educore.lms.storage.StorageService;
import com.educore.lms.user.Role;
import com.educore.lms.user.RoleName;
import com.educore.lms.user.RoleRepository;
import com.educore.lms.user.User;
import com.educore.lms.user.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestConstructor(autowireMode = TestConstructor.AutowireMode.ALL)
class SubmissionControllerIT {

    private static final String TEACHER_EMAIL = "sub.teacher@test.educore.local";
    private static final String STUDENT_EMAIL = "sub.student@test.educore.local";
    private static final String OTHER_STUDENT_EMAIL = "sub.other@test.educore.local";

    private final MockMvc mockMvc;
    private final ObjectMapper objectMapper;
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final CourseRepository courseRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final AssignmentRepository assignmentRepository;
    private final SubmissionRepository submissionRepository;
    private final AppNotificationRepository notificationRepository;
    private final StorageService storageService;
    private final PasswordEncoder passwordEncoder;

    private Assignment assignment;
    private User student;

    SubmissionControllerIT(
            MockMvc mockMvc,
            ObjectMapper objectMapper,
            UserRepository userRepository,
            RoleRepository roleRepository,
            CourseRepository courseRepository,
            EnrollmentRepository enrollmentRepository,
            AssignmentRepository assignmentRepository,
            SubmissionRepository submissionRepository,
            AppNotificationRepository notificationRepository,
            StorageService storageService,
            PasswordEncoder passwordEncoder
    ) {
        this.mockMvc = mockMvc;
        this.objectMapper = objectMapper;
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.courseRepository = courseRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.assignmentRepository = assignmentRepository;
        this.submissionRepository = submissionRepository;
        this.notificationRepository = notificationRepository;
        this.storageService = storageService;
        this.passwordEncoder = passwordEncoder;
    }

    @BeforeEach
    void setUp() {
        notificationRepository.deleteAll();
        submissionRepository.deleteAll();

        Role teacherRole = roleRepository.findByName(RoleName.TEACHER)
                .orElseGet(() -> roleRepository.save(Role.builder().name(RoleName.TEACHER).build()));
        Role studentRole = roleRepository.findByName(RoleName.STUDENT)
                .orElseGet(() -> roleRepository.save(Role.builder().name(RoleName.STUDENT).build()));

        User teacher = userRepository.findByEmail(TEACHER_EMAIL)
                .orElseGet(() -> userRepository.save(User.builder()
                        .fullName("Submission Teacher")
                        .email(TEACHER_EMAIL)
                        .password(passwordEncoder.encode("Password123"))
                        .roles(Set.of(teacherRole))
                        .build()));

        student = userRepository.findByEmail(STUDENT_EMAIL)
                .orElseGet(() -> userRepository.save(User.builder()
                        .fullName("Submission Student")
                        .email(STUDENT_EMAIL)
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

        Course course = courseRepository.findByCodeIgnoreCase("SUB101")
                .orElseGet(() -> courseRepository.save(Course.builder()
                        .code("SUB101")
                        .title("Compilers")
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

        List<Assignment> existingAssignments = assignmentRepository.findByCourseIdOrderByDueAtAsc(course.getId());
        if (existingAssignments.isEmpty()) {
            assignment = assignmentRepository.save(Assignment.builder()
                    .title("Parser Lab")
                    .course(course)
                    .dueAt(Instant.now().plus(3, ChronoUnit.DAYS))
                    .maxMarks(100.0)
                    .allowLateSubmission(true)
                    .latePenaltyPercent(10.0)
                    .published(true)
                    .build());
        } else {
            assignment = existingAssignments.getFirst();
        }
    }

    @AfterEach
    void tearDown() {
        List<Submission> submissions = submissionRepository.findAll();
        for (Submission s : submissions) {
            storageService.delete(s.getStorageKey());
        }
        submissionRepository.deleteAll();
        notificationRepository.deleteAll();
    }

    @Test
    @WithMockUser(username = STUDENT_EMAIL, roles = "STUDENT")
    void submitAndDownload_asEnrolledStudent_returns201And200() throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "parser-report.pdf",
                "application/pdf",
                "Parser report content".getBytes(StandardCharsets.UTF_8)
        );

        MvcResult result = mockMvc.perform(multipart("/api/assignments/{id}/submissions", assignment.getId())
                        .file(file))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.originalFileName").value("parser-report.pdf"))
                .andExpect(jsonPath("$.late").value(false))
                .andExpect(jsonPath("$.status").value("SUBMITTED"))
                .andReturn();

        Long submissionId = objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(get("/api/assignments/{id}/submissions", assignment.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        mockMvc.perform(get("/api/submissions/{id}/download", submissionId))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString("parser-report.pdf")));
    }

    @Test
    @WithMockUser(username = TEACHER_EMAIL, roles = "TEACHER")
    void pendingAndGrade_asOwnerTeacher_updatesDashboardPendingAndNotifiesStudent() throws Exception {
        Submission submission = submissionRepository.save(Submission.builder()
                .assignment(assignment)
                .student(student)
                .storageKey("submissions/test/sample.pdf")
                .originalFileName("sample.pdf")
                .contentType("application/pdf")
                .submittedAt(Instant.now())
                .late(false)
                .status(SubmissionStatus.SUBMITTED)
                .build());

        mockMvc.perform(get("/api/submissions/pending"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        mockMvc.perform(get("/api/dashboard/me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pendingSubmissionsToGrade").value(1));

        GradeSubmissionRequest gradeRequest = new GradeSubmissionRequest(88.0, "Well structured.");

        mockMvc.perform(patch("/api/submissions/{id}/grade", submission.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(gradeRequest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.finalMarks").value(88.0))
                .andExpect(jsonPath("$.letterGrade").value("A+"))
                .andExpect(jsonPath("$.status").value("GRADED"));

        assertThat(notificationRepository.countByRecipientEmailAndReadFalse(STUDENT_EMAIL)).isEqualTo(1L);
    }

    @Test
    @WithMockUser(username = OTHER_STUDENT_EMAIL, roles = "STUDENT")
    void submit_asUnenrolledStudent_returns403() throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "attempt.pdf",
                "application/pdf",
                "content".getBytes(StandardCharsets.UTF_8)
        );

        mockMvc.perform(multipart("/api/assignments/{id}/submissions", assignment.getId())
                        .file(file))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = STUDENT_EMAIL, roles = "STUDENT")
    void downloadSubmission_asSubmittingStudentReturns200AndOtherStudentReturns403() throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "my-work.pdf",
                "application/pdf",
                "Student work content".getBytes(StandardCharsets.UTF_8)
        );

        MvcResult result = mockMvc.perform(multipart("/api/assignments/{id}/submissions", assignment.getId())
                        .file(file))
                .andExpect(status().isCreated())
                .andReturn();

        Long submissionId = objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(get("/api/submissions/{id}/download", submissionId))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString("my-work.pdf")));

        mockMvc.perform(get("/api/submissions/{id}/download", submissionId)
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user(OTHER_STUDENT_EMAIL).roles("STUDENT")))
                .andExpect(status().isForbidden());
    }
}
