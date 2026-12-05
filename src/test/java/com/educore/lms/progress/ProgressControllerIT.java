package com.educore.lms.progress;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.educore.lms.assignment.AssignmentRepository;
import com.educore.lms.assignment.AssignmentRequest;
import com.educore.lms.course.Course;
import com.educore.lms.course.CourseRepository;
import com.educore.lms.enrollment.EnrollmentRepository;
import com.educore.lms.quiz.QuestionOptionRequest;
import com.educore.lms.quiz.QuestionRequest;
import com.educore.lms.quiz.QuestionType;
import com.educore.lms.quiz.QuizAttemptRepository;
import com.educore.lms.quiz.QuizRepository;
import com.educore.lms.quiz.QuizRequest;
import com.educore.lms.submission.GradeSubmissionRequest;
import com.educore.lms.submission.SubmissionRepository;
import com.educore.lms.support.ItFixtures;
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
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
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
class ProgressControllerIT {

    private static final String TEACHER_EMAIL = "progress.teacher@test.educore.local";
    private static final String STUDENT_EMAIL = "progress.student@test.educore.local";

    @TempDir
    static Path tempUploadDir;

    @DynamicPropertySource
    static void registerStorageProperties(DynamicPropertyRegistry registry) {
        registry.add("app.storage.type", () -> "local");
        registry.add("app.storage.local-dir", () -> tempUploadDir.toAbsolutePath().toString());
    }

    private final MockMvc mockMvc;
    private final ItFixtures fixtures;
    private final AssignmentRepository assignmentRepository;
    private final SubmissionRepository submissionRepository;
    private final QuizRepository quizRepository;
    private final QuizAttemptRepository quizAttemptRepository;

    private Course course;
    private User student;

    ProgressControllerIT(
            MockMvc mockMvc,
            ObjectMapper objectMapper,
            UserRepository userRepository,
            RoleRepository roleRepository,
            CourseRepository courseRepository,
            EnrollmentRepository enrollmentRepository,
            PasswordEncoder passwordEncoder,
            AssignmentRepository assignmentRepository,
            SubmissionRepository submissionRepository,
            QuizRepository quizRepository,
            QuizAttemptRepository quizAttemptRepository
    ) {
        this.mockMvc = mockMvc;
        this.fixtures = new ItFixtures(mockMvc, objectMapper, userRepository, roleRepository,
                courseRepository, enrollmentRepository, passwordEncoder);
        this.assignmentRepository = assignmentRepository;
        this.submissionRepository = submissionRepository;
        this.quizRepository = quizRepository;
        this.quizAttemptRepository = quizAttemptRepository;
    }

    @BeforeEach
    void setUp() {
        User teacher = fixtures.user(TEACHER_EMAIL, "Progress Teacher", RoleName.TEACHER);
        student = fixtures.user(STUDENT_EMAIL, "Progress Student", RoleName.STUDENT);
        course = fixtures.course("PROGIT101", "Compiler Design", teacher);
        fixtures.enroll(student, course);
    }

    @AfterEach
    void tearDown() {
        quizAttemptRepository.deleteAll(quizAttemptRepository.findByStudentIdAndQuizCourseId(student.getId(), course.getId()));
        quizRepository.deleteAll(quizRepository.findByCourseIdAndPublishedTrueOrderByCreatedAtDesc(course.getId()));
        submissionRepository.deleteAll(submissionRepository.findByStudentIdAndAssignmentCourseId(student.getId(), course.getId()));
        assignmentRepository.deleteAll(assignmentRepository.findByCourseIdAndPublishedTrueOrderByDueAtAsc(course.getId()));
    }

    @Test
    void getMyProgress_afterGradedSubmissionAndQuizAttempt_returnsWeightedPercentAndPendingTasks() throws Exception {
        String teacherAuth = fixtures.bearer(TEACHER_EMAIL);
        String studentAuth = fixtures.bearer(STUDENT_EMAIL);

        // Two published assignments: the student submits the first (graded 80/100) and skips the second.
        long gradedAssignmentId = createPublishedAssignment(teacherAuth, "Lexer", 5);
        createPublishedAssignment(teacherAuth, "Parser", 9);

        MockMultipartFile file = new MockMultipartFile(
                "file", "lexer.pdf", MediaType.APPLICATION_PDF_VALUE, "lexer".getBytes(StandardCharsets.UTF_8));
        MvcResult submitted = mockMvc.perform(multipart("/api/assignments/{id}/submissions", gradedAssignmentId)
                        .file(file)
                        .header(HttpHeaders.AUTHORIZATION, studentAuth))
                .andExpect(status().isCreated())
                .andReturn();
        long submissionId = fixtures.json(submitted).get("id").asLong();

        mockMvc.perform(patch("/api/submissions/{id}/grade", submissionId)
                        .header(HttpHeaders.AUTHORIZATION, teacherAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(fixtures.toJson(new GradeSubmissionRequest(80.0, "Good tokenizer"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("GRADED"));

        // Two published quizzes: the student scores 5/10 (50%) on the first and does not attempt the second.
        JsonNode attemptedQuiz = createPublishedQuiz(teacherAuth, "Grammars Quiz");
        createPublishedQuiz(teacherAuth, "Parsing Quiz");

        MvcResult started = mockMvc.perform(post("/api/quizzes/{id}/attempts", attemptedQuiz.get("id").asLong())
                        .header(HttpHeaders.AUTHORIZATION, studentAuth))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode attempt = fixtures.json(started);
        JsonNode questions = attempt.at("/quiz/questions");
        Map<Long, Set<Long>> answers = Map.of(
                questions.get(0).get("id").asLong(), Set.of(optionId(questions.get(0), "Right")),
                questions.get(1).get("id").asLong(), Set.of(optionId(questions.get(1), "Wrong")));
        mockMvc.perform(post("/api/attempts/{id}/submit", attempt.get("attemptId").asLong())
                        .header(HttpHeaders.AUTHORIZATION, studentAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(fixtures.toJson(answers)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.percentage").value(50.0));

        // Course % = 60% x assignments (80) + 40% x quizzes (50) = 68.0 -> B+ (3.25). Completion = 2 of 4 items.
        mockMvc.perform(get("/api/progress/me")
                        .header(HttpHeaders.AUTHORIZATION, studentAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.studentEmail").value(STUDENT_EMAIL))
                .andExpect(jsonPath("$.overallAveragePercent").value(68.0))
                .andExpect(jsonPath("$.overallLetterGrade").value("B+"))
                .andExpect(jsonPath("$.overallCgpa").value(3.25))
                .andExpect(jsonPath("$.courses.length()").value(1))
                .andExpect(jsonPath("$.courses[0].courseCode").value("PROGIT101"))
                .andExpect(jsonPath("$.courses[0].averageAssignmentPercent").value(80.0))
                .andExpect(jsonPath("$.courses[0].averageQuizPercent").value(50.0))
                .andExpect(jsonPath("$.courses[0].overallPercent").value(68.0))
                .andExpect(jsonPath("$.courses[0].completionPercent").value(50.0))
                .andExpect(jsonPath("$.pendingTasks.length()").value(2))
                .andExpect(jsonPath("$.pendingTasks[0].type").value("ASSIGNMENT"))
                .andExpect(jsonPath("$.pendingTasks[0].title").value("Parser"))
                .andExpect(jsonPath("$.pendingTasks[0].overdue").value(false))
                .andExpect(jsonPath("$.pendingTasks[1].type").value("QUIZ"))
                .andExpect(jsonPath("$.pendingTasks[1].title").value("Parsing Quiz"));
    }

    private long createPublishedAssignment(String teacherAuth, String title, int dueInDays) throws Exception {
        AssignmentRequest request = new AssignmentRequest(
                title, "Implement the " + title.toLowerCase(), Instant.now().plus(dueInDays, ChronoUnit.DAYS), 100.0, false, 0.0);
        MvcResult created = mockMvc.perform(post("/api/courses/{courseId}/assignments", course.getId())
                        .header(HttpHeaders.AUTHORIZATION, teacherAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(fixtures.toJson(request)))
                .andExpect(status().isCreated())
                .andReturn();
        long id = fixtures.json(created).get("id").asLong();
        mockMvc.perform(patch("/api/assignments/{id}/publish", id)
                        .header(HttpHeaders.AUTHORIZATION, teacherAuth))
                .andExpect(status().isOk());
        return id;
    }

    /** A quiz with two 5-mark single-choice questions, so one right answer scores 50%. */
    private JsonNode createPublishedQuiz(String teacherAuth, String title) throws Exception {
        MvcResult created = mockMvc.perform(post("/api/courses/{courseId}/quizzes", course.getId())
                        .header(HttpHeaders.AUTHORIZATION, teacherAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(fixtures.toJson(new QuizRequest(title, null, null, null, 20, 1, false))))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode quiz = fixtures.json(created);
        for (int position = 1; position <= 2; position++) {
            QuestionRequest question = new QuestionRequest("Question " + position, QuestionType.SINGLE_CHOICE, 5.0, position,
                    List.of(new QuestionOptionRequest("Right", true, 1), new QuestionOptionRequest("Wrong", false, 2)));
            mockMvc.perform(post("/api/quizzes/{id}/questions", quiz.get("id").asLong())
                            .header(HttpHeaders.AUTHORIZATION, teacherAuth)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(fixtures.toJson(question)))
                    .andExpect(status().isCreated());
        }
        mockMvc.perform(patch("/api/quizzes/{id}/publish", quiz.get("id").asLong())
                        .header(HttpHeaders.AUTHORIZATION, teacherAuth))
                .andExpect(status().isOk());
        return quiz;
    }

    private static long optionId(JsonNode question, String text) {
        for (JsonNode option : question.get("options")) {
            if (option.get("text").asText().equals(text)) {
                return option.get("id").asLong();
            }
        }
        throw new IllegalStateException("Option not found: " + text);
    }
}
