package com.educore.lms.quiz;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.educore.lms.course.Course;
import com.educore.lms.course.CourseRepository;
import com.educore.lms.enrollment.EnrollmentRepository;
import com.educore.lms.support.ItFixtures;
import com.educore.lms.user.RoleName;
import com.educore.lms.user.RoleRepository;
import com.educore.lms.user.User;
import com.educore.lms.user.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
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

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestConstructor(autowireMode = TestConstructor.AutowireMode.ALL)
class QuizSecurityIT {

    private static final String TEACHER_EMAIL = "quizsec.teacher@test.educore.local";
    private static final String ENROLLED_EMAIL = "quizsec.enrolled@test.educore.local";
    private static final String OUTSIDER_EMAIL = "quizsec.outsider@test.educore.local";

    private final MockMvc mockMvc;
    private final ItFixtures fixtures;
    private final QuizRepository quizRepository;
    private final QuizAttemptRepository quizAttemptRepository;

    private Course course;
    private Quiz quiz;

    QuizSecurityIT(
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
        User teacher = fixtures.user(TEACHER_EMAIL, "Quizsec Teacher", RoleName.TEACHER);
        User enrolled = fixtures.user(ENROLLED_EMAIL, "Quizsec Enrolled", RoleName.STUDENT);
        fixtures.user(OUTSIDER_EMAIL, "Quizsec Outsider", RoleName.STUDENT);
        course = fixtures.course("QSEC101", "Computer Security", teacher);
        fixtures.enroll(enrolled, course);

        Quiz published = Quiz.builder()
                .title("Published Security Quiz")
                .course(course)
                .published(true)
                .maxAttempts(1)
                .build();
        Question question = Question.builder()
                .text("TLS protects data in transit.")
                .type(QuestionType.TRUE_FALSE)
                .marks(1.0)
                .position(1)
                .build();
        question.addOption(QuestionOption.builder().text("True").correct(true).position(1).build());
        question.addOption(QuestionOption.builder().text("False").correct(false).position(2).build());
        published.addQuestion(question);
        quiz = quizRepository.save(published);
    }

    @AfterEach
    void tearDown() {
        quizAttemptRepository.deleteAll();
        quizRepository.deleteAll(quizRepository.findAll().stream()
                .filter(q -> q.getCourse().getId().equals(course.getId()))
                .toList());
    }

    @Test
    void startAttempt_studentNotEnrolled_returns403() throws Exception {
        mockMvc.perform(post("/api/quizzes/{id}/attempts", quiz.getId())
                        .header(HttpHeaders.AUTHORIZATION, fixtures.bearer(OUTSIDER_EMAIL)))
                .andExpect(status().isForbidden());

        assertThat(quizAttemptRepository.findByQuizIdOrderByStartedAtDesc(quiz.getId())).isEmpty();
    }

    @Test
    void startAttempt_studentEnrolled_returns201() throws Exception {
        // Control case: the same quiz is open to an enrolled student, so the 403 above comes from enrollment.
        mockMvc.perform(post("/api/quizzes/{id}/attempts", quiz.getId())
                        .header(HttpHeaders.AUTHORIZATION, fixtures.bearer(ENROLLED_EMAIL)))
                .andExpect(status().isCreated());
    }

    @Test
    void createQuiz_asStudent_returns403() throws Exception {
        long quizCountBefore = quizRepository.count();
        QuizRequest request = new QuizRequest("Sneaky Quiz", null, null, null, 10, 1, false);

        mockMvc.perform(post("/api/courses/{courseId}/quizzes", course.getId())
                        .header(HttpHeaders.AUTHORIZATION, fixtures.bearer(ENROLLED_EMAIL))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(fixtures.toJson(request)))
                .andExpect(status().isForbidden());

        assertThat(quizRepository.count()).isEqualTo(quizCountBefore);
    }
}
