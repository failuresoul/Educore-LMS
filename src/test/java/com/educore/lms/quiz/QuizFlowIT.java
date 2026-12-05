package com.educore.lms.quiz;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.educore.lms.course.Course;
import com.educore.lms.course.CourseRepository;
import com.educore.lms.enrollment.EnrollmentRepository;
import com.educore.lms.support.ItFixtures;
import com.educore.lms.user.RoleName;
import com.educore.lms.user.RoleRepository;
import com.educore.lms.user.User;
import com.educore.lms.user.UserRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestConstructor(autowireMode = TestConstructor.AutowireMode.ALL)
class QuizFlowIT {

    private static final String TEACHER_EMAIL = "quizflow.teacher@test.educore.local";
    private static final String STUDENT_EMAIL = "quizflow.student@test.educore.local";

    private final MockMvc mockMvc;
    private final ItFixtures fixtures;
    private final QuizRepository quizRepository;
    private final QuizAttemptRepository quizAttemptRepository;

    private Course course;

    QuizFlowIT(
            MockMvc mockMvc,
            ObjectMapper objectMapper,
            UserRepository userRepository,
            RoleRepository roleRepository,
            CourseRepository courseRepository,
            EnrollmentRepository enrollmentRepository,
            PasswordEncoder passwordEncoder,
            QuizRepository quizRepository,
            QuizAttemptRepository quizAttemptRepository
    ) {
        this.mockMvc = mockMvc;
        this.fixtures = new ItFixtures(mockMvc, objectMapper, userRepository, roleRepository,
                courseRepository, enrollmentRepository, passwordEncoder);
        this.quizRepository = quizRepository;
        this.quizAttemptRepository = quizAttemptRepository;
    }

    @BeforeEach
    void setUp() {
        User teacher = fixtures.user(TEACHER_EMAIL, "Quizflow Teacher", RoleName.TEACHER);
        User student = fixtures.user(STUDENT_EMAIL, "Quizflow Student", RoleName.STUDENT);
        course = fixtures.course("QFLOW101", "Data Structures", teacher);
        fixtures.enroll(student, course);
    }

    @AfterEach
    void tearDown() {
        // Attempts reference quizzes without cascade, so remove them first.
        quizAttemptRepository.deleteAll();
        quizRepository.deleteAll(quizRepository.findAll().stream()
                .filter(quiz -> quiz.getCourse().getId().equals(course.getId()))
                .toList());
    }

    @Test
    void quizLifecycle_threeQuestionTypes_gradesAttemptsHidesAnswersAndEnforcesMaxAttempts() throws Exception {
        String teacherAuth = fixtures.bearer(TEACHER_EMAIL);
        String studentAuth = fixtures.bearer(STUDENT_EMAIL);

        // 1. Teacher creates a quiz (2 attempts allowed) and adds one question of each type: 10 marks.
        QuizRequest quizRequest = new QuizRequest("Midterm Practice", "Answer every question", null, null, 30, 2, false);
        MvcResult created = mockMvc.perform(post("/api/courses/{courseId}/quizzes", course.getId())
                        .header(HttpHeaders.AUTHORIZATION, teacherAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(fixtures.toJson(quizRequest)))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andReturn();
        long quizId = fixtures.json(created).get("id").asLong();

        addQuestion(teacherAuth, quizId, new QuestionRequest("Which structure is LIFO?", QuestionType.SINGLE_CHOICE, 2.0, 1,
                List.of(new QuestionOptionRequest("Queue", false, 1), new QuestionOptionRequest("Stack", true, 2))));
        addQuestion(teacherAuth, quizId, new QuestionRequest("Which are balanced trees?", QuestionType.MULTIPLE_CHOICE, 4.0, 2,
                List.of(new QuestionOptionRequest("AVL tree", true, 1),
                        new QuestionOptionRequest("Red-black tree", true, 2),
                        new QuestionOptionRequest("Linked list", false, 3))));
        addQuestion(teacherAuth, quizId, new QuestionRequest("A hash map lookup is O(1) on average.", QuestionType.TRUE_FALSE, 4.0, 3,
                List.of(new QuestionOptionRequest("True", true, 1), new QuestionOptionRequest("False", false, 2))));

        mockMvc.perform(patch("/api/quizzes/{id}/publish", quizId)
                        .header(HttpHeaders.AUTHORIZATION, teacherAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.published").value(true))
                .andExpect(jsonPath("$.totalMarks").value(10.0));

        // 2. Student starts an attempt: questions are returned, correct flags are not.
        MvcResult started = startAttempt(studentAuth, quizId);
        String startBody = started.getResponse().getContentAsString();
        assertThat(startBody).doesNotContain("\"correct\"").doesNotContain("correctOptionIds");
        JsonNode startJson = fixtures.json(started);
        assertThat(startJson.at("/quiz/questions")).hasSize(3);
        Map<String, Long> options = optionIdsByText(startJson.at("/quiz/questions"));
        Map<String, Long> questions = questionIdsByType(startJson.at("/quiz/questions"));

        // 3. Single choice right (2) + multiple choice one right, one wrong (0) + true/false right (4) = 6/10 -> 60% -> B.
        Map<Long, Set<Long>> firstAnswers = Map.of(
                questions.get("SINGLE_CHOICE"), Set.of(options.get("Stack")),
                questions.get("MULTIPLE_CHOICE"), Set.of(options.get("AVL tree"), options.get("Linked list")),
                questions.get("TRUE_FALSE"), Set.of(options.get("True")));
        submit(studentAuth, startJson.get("attemptId").asLong(), firstAnswers)
                .andExpect(jsonPath("$.status").value("SUBMITTED"))
                .andExpect(jsonPath("$.attemptNumber").value(1))
                .andExpect(jsonPath("$.score").value(6.0))
                .andExpect(jsonPath("$.totalMarks").value(10.0))
                .andExpect(jsonPath("$.percentage").value(60.0))
                .andExpect(jsonPath("$.letterGrade").value("B"))
                .andExpect(jsonPath("$.answersRevealed").value(false));

        // 4. Second attempt, all correct: 10/10 -> 100% -> A+.
        JsonNode secondStart = fixtures.json(startAttempt(studentAuth, quizId));
        Map<Long, Set<Long>> allCorrect = Map.of(
                questions.get("SINGLE_CHOICE"), Set.of(options.get("Stack")),
                questions.get("MULTIPLE_CHOICE"), Set.of(options.get("AVL tree"), options.get("Red-black tree")),
                questions.get("TRUE_FALSE"), Set.of(options.get("True")));
        submit(studentAuth, secondStart.get("attemptId").asLong(), allCorrect)
                .andExpect(jsonPath("$.attemptNumber").value(2))
                .andExpect(jsonPath("$.score").value(10.0))
                .andExpect(jsonPath("$.percentage").value(100.0))
                .andExpect(jsonPath("$.letterGrade").value("A+"));

        // 5. A third attempt exceeds maxAttempts = 2.
        mockMvc.perform(post("/api/quizzes/{id}/attempts", quizId)
                        .header(HttpHeaders.AUTHORIZATION, studentAuth))
                .andExpect(status().isConflict());
    }

    private void addQuestion(String teacherAuth, long quizId, QuestionRequest request) throws Exception {
        mockMvc.perform(post("/api/quizzes/{id}/questions", quizId)
                        .header(HttpHeaders.AUTHORIZATION, teacherAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(fixtures.toJson(request)))
                .andExpect(status().isCreated());
    }

    private MvcResult startAttempt(String studentAuth, long quizId) throws Exception {
        return mockMvc.perform(post("/api/quizzes/{id}/attempts", quizId)
                        .header(HttpHeaders.AUTHORIZATION, studentAuth))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andReturn();
    }

    private ResultActions submit(
            String studentAuth, long attemptId, Map<Long, Set<Long>> answers) throws Exception {
        return mockMvc.perform(post("/api/attempts/{attemptId}/submit", attemptId)
                        .header(HttpHeaders.AUTHORIZATION, studentAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(fixtures.toJson(answers)))
                .andExpect(status().isOk());
    }

    private static Map<String, Long> optionIdsByText(JsonNode questionsJson) {
        Map<String, Long> ids = new HashMap<>();
        questionsJson.forEach(q -> q.get("options").forEach(o -> ids.put(o.get("text").asText(), o.get("id").asLong())));
        return ids;
    }

    private static Map<String, Long> questionIdsByType(JsonNode questionsJson) {
        Map<String, Long> ids = new HashMap<>();
        questionsJson.forEach(q -> ids.put(q.get("type").asText(), q.get("id").asLong()));
        return ids;
    }
}
