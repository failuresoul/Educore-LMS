package com.educore.lms.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.educore.lms.assignment.Assignment;
import com.educore.lms.assignment.AssignmentRepository;
import com.educore.lms.course.Course;
import com.educore.lms.course.CourseRepository;
import com.educore.lms.course.CourseRequest;
import com.educore.lms.enrollment.Enrollment;
import com.educore.lms.enrollment.EnrollmentRepository;
import com.educore.lms.enrollment.EnrollmentStatus;
import com.educore.lms.notice.NoticePriority;
import com.educore.lms.notice.NoticeRequest;
import com.educore.lms.quiz.AttemptStatus;
import com.educore.lms.quiz.Quiz;
import com.educore.lms.quiz.QuizAttempt;
import com.educore.lms.quiz.QuizAttemptRepository;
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
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestConstructor(autowireMode = TestConstructor.AutowireMode.ALL)
class RoleAccessMatrixIT {

    private final MockMvc mockMvc;
    private final ObjectMapper objectMapper;
    private final JwtService jwtService;
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final CourseRepository courseRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final AssignmentRepository assignmentRepository;
    private final SubmissionRepository submissionRepository;
    private final QuizRepository quizRepository;
    private final QuizAttemptRepository quizAttemptRepository;
    private final PasswordEncoder passwordEncoder;

    private final AtomicInteger uniqueCounter = new AtomicInteger(1);

    private String adminJwt;
    private String teacherJwt;
    private String otherTeacherJwt;
    private String studentJwt;
    private String otherStudentJwt;

    private Long ownedCourseId;
    private Long enrollableCourseId;
    private Long quizId;
    private Long studentSubmissionId;
    private Long studentAttemptId;

    RoleAccessMatrixIT(
            MockMvc mockMvc,
            ObjectMapper objectMapper,
            JwtService jwtService,
            UserRepository userRepository,
            RoleRepository roleRepository,
            CourseRepository courseRepository,
            EnrollmentRepository enrollmentRepository,
            AssignmentRepository assignmentRepository,
            SubmissionRepository submissionRepository,
            QuizRepository quizRepository,
            QuizAttemptRepository quizAttemptRepository,
            PasswordEncoder passwordEncoder
    ) {
        this.mockMvc = mockMvc;
        this.objectMapper = objectMapper;
        this.jwtService = jwtService;
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.courseRepository = courseRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.assignmentRepository = assignmentRepository;
        this.submissionRepository = submissionRepository;
        this.quizRepository = quizRepository;
        this.quizAttemptRepository = quizAttemptRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @BeforeAll
    void seedFixtures() {
        User admin = findOrCreateUser("Matrix Admin", "matrix.admin@test.educore.local", RoleName.ADMIN);
        User teacher = findOrCreateUser("Matrix Teacher", "matrix.teacher@test.educore.local", RoleName.TEACHER);
        User otherTeacher = findOrCreateUser("Other Teacher", "matrix.other.teacher@test.educore.local", RoleName.TEACHER);
        User student = findOrCreateUser("Matrix Student", "matrix.student@test.educore.local", RoleName.STUDENT);
        User otherStudent = findOrCreateUser("Other Student", "matrix.other.student@test.educore.local", RoleName.STUDENT);

        adminJwt = jwtService.generateToken(admin);
        teacherJwt = jwtService.generateToken(teacher);
        otherTeacherJwt = jwtService.generateToken(otherTeacher);
        studentJwt = jwtService.generateToken(student);
        otherStudentJwt = jwtService.generateToken(otherStudent);

        Course ownedCourse = courseRepository.findByCodeIgnoreCase("MTX101").orElseGet(() -> courseRepository.save(
                Course.builder()
                        .code("MTX101")
                        .title("Security Matrix Course")
                        .description("Owned by matrix teacher")
                        .credit(3.0)
                        .published(true)
                        .teacher(teacher)
                        .build()
        ));
        ownedCourseId = ownedCourse.getId();

        Course enrollableCourse = courseRepository.findByCodeIgnoreCase("MTX102").orElseGet(() -> courseRepository.save(
                Course.builder()
                        .code("MTX102")
                        .title("Open Enrollment Course")
                        .description("Available for enrollment test")
                        .credit(3.0)
                        .published(true)
                        .teacher(teacher)
                        .build()
        ));
        enrollableCourseId = enrollableCourse.getId();

        enrollmentRepository.findByStudentIdAndCourseId(student.getId(), ownedCourseId)
                .orElseGet(() -> enrollmentRepository.save(Enrollment.builder()
                        .student(student)
                        .course(ownedCourse)
                        .enrolledAt(Instant.now())
                        .status(EnrollmentStatus.ACTIVE)
                        .build()));

        Assignment assignment = assignmentRepository.findByCourseIdOrderByDueAtAsc(ownedCourseId).stream()
                .findFirst()
                .orElseGet(() -> assignmentRepository.save(Assignment.builder()
                        .course(ownedCourse)
                        .title("Matrix Assignment")
                        .dueAt(Instant.now().plus(7, ChronoUnit.DAYS))
                        .maxMarks(100.0)
                        .allowLateSubmission(false)
                        .latePenaltyPercent(0.0)
                        .published(true)
                        .build()));

        Submission submission = submissionRepository.findByAssignmentIdAndStudentId(assignment.getId(), student.getId())
                .orElseGet(() -> submissionRepository.save(Submission.builder()
                        .assignment(assignment)
                        .student(student)
                        .storageKey("submissions/matrix-dummy.txt")
                        .originalFileName("answer.txt")
                        .contentType("text/plain")
                        .submittedAt(Instant.now())
                        .late(false)
                        .status(SubmissionStatus.SUBMITTED)
                        .build()));
        studentSubmissionId = submission.getId();

        Quiz quiz = quizRepository.findByCourseIdOrderByCreatedAtDesc(ownedCourseId).stream()
                .findFirst()
                .orElseGet(() -> quizRepository.save(Quiz.builder()
                        .course(ownedCourse)
                        .title("Matrix Quiz")
                        .timeLimitMinutes(30)
                        .maxAttempts(2)
                        .published(true)
                        .opensAt(Instant.now().minus(1, ChronoUnit.HOURS))
                        .closesAt(Instant.now().plus(2, ChronoUnit.HOURS))
                        .build()));
        quizId = quiz.getId();

        QuizAttempt attempt = quizAttemptRepository.findByQuizIdAndStudentIdOrderByStartedAtDesc(quizId, student.getId())
                .stream()
                .findFirst()
                .orElseGet(() -> quizAttemptRepository.save(QuizAttempt.builder()
                        .quiz(quiz)
                        .student(student)
                        .attemptNumber(1)
                        .startedAt(Instant.now().minus(5, ChronoUnit.MINUTES))
                        .submittedAt(Instant.now())
                        .score(80.0)
                        .percentage(80.0)
                        .letterGrade("A+")
                        .status(AttemptStatus.SUBMITTED)
                        .build()));
        studentAttemptId = attempt.getId();
    }

    Stream<Arguments> accessMatrix() {
        return Stream.of(
                Arguments.of("GET", "/api/admin/users", null, 200, 403, 403, 401),
                Arguments.of("GET", "/api/auth/me", null, 200, 200, 200, 401),
                Arguments.of("GET", "/api/dashboard/me", null, 200, 200, 200, 401),
                Arguments.of("GET", "/api/courses", null, 200, 200, 200, 401),
                Arguments.of("POST", "/api/courses", "COURSE", 201, 201, 403, 401),
                Arguments.of("GET", "/api/courses/" + ownedCourseId + "/students", null, 200, 200, 403, 401),
                Arguments.of("POST", "/api/courses/" + enrollableCourseId + "/enroll", null, 403, 403, 201, 401),
                Arguments.of("GET", "/api/assignments/upcoming", null, 403, 403, 200, 401),
                Arguments.of("GET", "/api/submissions/pending", null, 200, 200, 403, 401),
                Arguments.of("GET", "/api/quizzes/" + quizId + "/attempts", null, 200, 200, 403, 401),
                Arguments.of("POST", "/api/notices", "NOTICE", 201, 403, 403, 401),
                Arguments.of("GET", "/api/notifications/me", null, 200, 200, 200, 401),
                Arguments.of("GET", "/api/progress/me", null, 403, 403, 200, 401),
                Arguments.of("GET", "/api/progress/courses/" + ownedCourseId + "/students", null, 200, 200, 403, 401)
        );
    }

    @ParameterizedTest(name = "{0} {1} -> ADMIN={3}, TEACHER={4}, STUDENT={5}, ANON={6}")
    @MethodSource("accessMatrix")
    void endpointAccessMatrix_withRealJwts_enforcesRolePermissions(
            String method,
            String path,
            String bodyType,
            int expectedAdminStatus,
            int expectedTeacherStatus,
            int expectedStudentStatus,
            int expectedAnonStatus
    ) throws Exception {
        performAndExpect(method, path, bodyType, adminJwt, expectedAdminStatus);
        performAndExpect(method, path, bodyType, teacherJwt, expectedTeacherStatus);
        performAndExpect(method, path, bodyType, studentJwt, expectedStudentStatus);
        performAndExpect(method, path, bodyType, null, expectedAnonStatus);
    }

    @Test
    void updateCourse_byDifferentTeacher_returns403() throws Exception {
        CourseRequest request = new CourseRequest("MTX101", "Hijacked Title", "Unauthorized", 3.0, true);
        mockMvc.perform(put("/api/courses/{id}", ownedCourseId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + otherTeacherJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden());
    }

    @Test
    void downloadSubmission_byAnotherStudent_returns403() throws Exception {
        mockMvc.perform(get("/api/submissions/{id}/download", studentSubmissionId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + otherStudentJwt))
                .andExpect(status().isForbidden());
    }

    @Test
    void getQuizAttempt_byAnotherStudent_returns403() throws Exception {
        mockMvc.perform(get("/api/attempts/{attemptId}", studentAttemptId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + otherStudentJwt))
                .andExpect(status().isForbidden());
    }

    @Test
    void getMyQuizAttempts_byUnenrolledStudent_returns403() throws Exception {
        mockMvc.perform(get("/api/quizzes/{id}/attempts/me", quizId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + otherStudentJwt))
                .andExpect(status().isForbidden());
    }

    private void performAndExpect(String method, String path, String bodyType, String jwt, int expectedStatus)
            throws Exception {
        MockHttpServletRequestBuilder builder = MockMvcRequestBuilders.request(HttpMethod.valueOf(method), path);
        if (jwt != null) {
            builder.header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt);
        }
        if ("COURSE".equals(bodyType)) {
            int seq = uniqueCounter.getAndIncrement();
            CourseRequest body = new CourseRequest("MTX9" + seq, "Matrix Course " + seq, "Desc", 3.0, false);
            builder.contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(body));
        } else if ("NOTICE".equals(bodyType)) {
            NoticeRequest body = new NoticeRequest("Global Notice", "Audit body", NoticePriority.NORMAL, false, null);
            builder.contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(body));
        }
        mockMvc.perform(builder).andExpect(status().is(expectedStatus));
    }

    private User findOrCreateUser(String fullName, String email, RoleName roleName) {
        return userRepository.findByEmail(email).orElseGet(() -> {
            Role role = roleRepository.findByName(roleName).orElseThrow();
            return userRepository.save(User.builder()
                    .fullName(fullName)
                    .email(email)
                    .password(passwordEncoder.encode("MatrixPass123!"))
                    .enabled(true)
                    .roles(Set.of(role))
                    .build());
        });
    }
}
