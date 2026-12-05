package com.educore.lms.quiz;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.educore.lms.course.Course;
import com.educore.lms.course.CourseRepository;
import com.educore.lms.enrollment.Enrollment;
import com.educore.lms.enrollment.EnrollmentRepository;
import com.educore.lms.enrollment.EnrollmentStatus;
import com.educore.lms.notification.AppNotificationRepository;
import com.educore.lms.user.Role;
import com.educore.lms.user.RoleName;
import com.educore.lms.user.RoleRepository;
import com.educore.lms.user.User;
import com.educore.lms.user.UserRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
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
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestConstructor(autowireMode = TestConstructor.AutowireMode.ALL)
class QuizControllerIT {

    private final MockMvc mockMvc;
    private final ObjectMapper objectMapper;
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final CourseRepository courseRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final QuizRepository quizRepository;
    private final AppNotificationRepository notificationRepository;
    private final PasswordEncoder passwordEncoder;

    private Course course;
    private User student;

    QuizControllerIT(
            MockMvc mockMvc,
            ObjectMapper objectMapper,
            UserRepository userRepository,
            RoleRepository roleRepository,
            CourseRepository courseRepository,
            EnrollmentRepository enrollmentRepository,
            QuizRepository quizRepository,
            AppNotificationRepository notificationRepository,
            PasswordEncoder passwordEncoder
    ) {
        this.mockMvc = mockMvc;
        this.objectMapper = objectMapper;
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.courseRepository = courseRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.quizRepository = quizRepository;
        this.notificationRepository = notificationRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @BeforeEach
    void setUp() {
        notificationRepository.deleteAll();
        quizRepository.deleteAll();

        Role teacherRole = roleRepository.findByName(RoleName.TEACHER)
                .orElseGet(() -> roleRepository.save(Role.builder().name(RoleName.TEACHER).build()));
        Role studentRole = roleRepository.findByName(RoleName.STUDENT)
                .orElseGet(() -> roleRepository.save(Role.builder().name(RoleName.STUDENT).build()));

        User teacher = userRepository.findByEmail("quiz.teacher@test.educore.local")
                .orElseGet(() -> userRepository.save(User.builder()
                        .fullName("Quiz Teacher")
                        .email("quiz.teacher@test.educore.local")
                        .password(passwordEncoder.encode("Password123"))
                        .roles(Set.of(teacherRole))
                        .build()));

        student = userRepository.findByEmail("quiz.student@test.educore.local")
                .orElseGet(() -> userRepository.save(User.builder()
                        .fullName("Quiz Student")
                        .email("quiz.student@test.educore.local")
                        .password(passwordEncoder.encode("Password123"))
                        .roles(Set.of(studentRole))
                        .build()));

        course = courseRepository.findByCodeIgnoreCase("QUIZ101")
                .orElseGet(() -> courseRepository.save(Course.builder()
                        .code("QUIZ101")
                        .title("Software Testing")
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

    @AfterEach
    void tearDown() {
        notificationRepository.deleteAll();
        quizRepository.deleteAll();
    }

    @Test
    @WithMockUser(username = "quiz.teacher@test.educore.local", roles = "TEACHER")
    void quizCrudAndPublish_asOwnerTeacher_succeedsAndNotifiesStudent() throws Exception {
        QuizRequest createQuizReq = new QuizRequest(
                "Week 1 Quiz",
                "Read carefully",
                Instant.parse("2026-12-10T10:00:00Z"),
                Instant.parse("2026-12-10T12:00:00Z"),
                30,
                2,
                false
        );

        MvcResult createResult = mockMvc.perform(post("/api/courses/{courseId}/quizzes", course.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createQuizReq)))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.title").value("Week 1 Quiz"))
                .andExpect(jsonPath("$.published").value(false))
                .andReturn();

        Long quizId = objectMapper.readTree(createResult.getResponse().getContentAsString()).get("id").asLong();

        // Cannot publish empty quiz
        mockMvc.perform(patch("/api/quizzes/{id}/publish", quizId))
                .andExpect(status().isBadRequest());

        // Add question
        QuestionRequest addQuestionReq = new QuestionRequest(
                "2 + 2 = ?",
                QuestionType.SINGLE_CHOICE,
                5.0,
                1,
                List.of(
                        new QuestionOptionRequest("3", false, 1),
                        new QuestionOptionRequest("4", true, 2)
                )
        );

        MvcResult qResult = mockMvc.perform(post("/api/quizzes/{id}/questions", quizId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(addQuestionReq)))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.options[1].correct").value(true))
                .andReturn();

        Long questionId = objectMapper.readTree(qResult.getResponse().getContentAsString()).get("id").asLong();

        // Update question
        QuestionRequest updateQuestionReq = new QuestionRequest(
                "2 + 2 equals 4",
                QuestionType.TRUE_FALSE,
                10.0,
                1,
                List.of(
                        new QuestionOptionRequest("True", true, 1),
                        new QuestionOptionRequest("False", false, 2)
                )
        );
        mockMvc.perform(put("/api/questions/{qid}", questionId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateQuestionReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.marks").value(10.0));

        // Publish quiz -> notifies enrolled student
        mockMvc.perform(patch("/api/quizzes/{id}/publish", quizId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.published").value(true))
                .andExpect(jsonPath("$.totalMarks").value(10.0));

        assertThat(notificationRepository.countByRecipientEmailAndReadFalse(student.getEmail())).isEqualTo(1L);

        // Delete question then delete quiz
        mockMvc.perform(delete("/api/questions/{qid}", questionId))
                .andExpect(status().isNoContent());

        mockMvc.perform(delete("/api/quizzes/{id}", quizId))
                .andExpect(status().isNoContent());
    }

    @Test
    @WithMockUser(username = "quiz.student@test.educore.local", roles = "STUDENT")
    void getQuizById_asEnrolledStudent_hidesCorrectFlags() throws Exception {
        Quiz quiz = Quiz.builder()
                .title("Published Quiz")
                .course(course)
                .published(true)
                .maxAttempts(1)
                .build();
        Question question = Question.builder()
                .text("Capital of France?")
                .type(QuestionType.SINGLE_CHOICE)
                .marks(5.0)
                .position(1)
                .build();
        question.addOption(QuestionOption.builder().text("Paris").correct(true).position(1).build());
        question.addOption(QuestionOption.builder().text("Berlin").correct(false).position(2).build());
        quiz.addQuestion(question);
        quiz = quizRepository.save(quiz);

        MvcResult result = mockMvc.perform(get("/api/quizzes/{id}", quiz.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Published Quiz"))
                .andExpect(jsonPath("$.questions[0].options[0].text").value("Paris"))
                .andReturn();

        JsonNode root = objectMapper.readTree(result.getResponse().getContentAsString());
        JsonNode options = root.get("questions").get(0).get("options");
        assertThat(options.get(0).has("correct")).isFalse();
        assertThat(options.get(1).has("correct")).isFalse();
    }
}
