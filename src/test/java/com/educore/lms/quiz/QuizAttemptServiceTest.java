package com.educore.lms.quiz;

import com.educore.lms.common.exception.BadRequestException;
import com.educore.lms.common.exception.ConflictException;
import com.educore.lms.common.exception.ForbiddenOperationException;
import com.educore.lms.course.Course;
import com.educore.lms.enrollment.EnrollmentService;
import com.educore.lms.notification.NotificationService;
import com.educore.lms.user.Role;
import com.educore.lms.user.RoleName;
import com.educore.lms.user.User;
import com.educore.lms.user.UserRepository;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class QuizAttemptServiceTest {

    @Mock
    private QuizAttemptRepository quizAttemptRepository;

    @Mock
    private QuizRepository quizRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private EnrollmentService enrollmentService;

    @Mock
    private NotificationService notificationService;

    private QuizAttemptService quizAttemptService;

    private User student;
    private Course course;
    private Quiz quiz;

    @BeforeEach
    void setUp() {
        QuestionGraderFactory graderFactory = new QuestionGraderFactory(List.of(
                new SingleChoiceGrader(),
                new TrueFalseGrader(),
                new MultipleChoiceGrader()
        ));
        quizAttemptService = new QuizAttemptService(
                quizAttemptRepository,
                quizRepository,
                userRepository,
                enrollmentService,
                graderFactory,
                notificationService,
                new QuizMapper(),
                new QuizAttemptMapper(),
                new SimpleMeterRegistry()
        );

        student = User.builder()
                .fullName("Student One")
                .email("student@educore.local")
                .password("encoded")
                .roles(Set.of(Role.builder().name(RoleName.STUDENT).build()))
                .build();
        student.setId(5L);

        course = Course.builder().code("CS201").title("Algorithms").build();
        course.setId(10L);

        QuestionOption opt1 = QuestionOption.builder().text("O(log n)").correct(true).position(1).build();
        opt1.setId(101L);
        QuestionOption opt2 = QuestionOption.builder().text("O(n^2)").correct(false).position(2).build();
        opt2.setId(102L);

        Question question = Question.builder()
                .text("Binary search complexity?")
                .type(QuestionType.SINGLE_CHOICE)
                .marks(10.0)
                .position(1)
                .options(List.of(opt1, opt2))
                .build();
        question.setId(100L);

        quiz = Quiz.builder()
                .title("Midterm Quiz")
                .course(course)
                .published(true)
                .maxAttempts(2)
                .timeLimitMinutes(30)
                .opensAt(Instant.now().minusSeconds(3600))
                .closesAt(Instant.now().plusSeconds(3600))
                .questions(List.of(question))
                .build();
        quiz.setId(20L);
    }

    @Test
    void startAttempt_maxAttemptsExceeded_throwsConflictException() {
        when(userRepository.findByEmail(student.getEmail())).thenReturn(Optional.of(student));
        when(quizRepository.findById(quiz.getId())).thenReturn(Optional.of(quiz));
        when(enrollmentService.isEnrolled(student.getId(), course.getId())).thenReturn(true);
        when(quizAttemptRepository.countByQuizIdAndStudentId(quiz.getId(), student.getId())).thenReturn(2);

        assertThatThrownBy(() -> quizAttemptService.startAttempt(quiz.getId(), student.getEmail()))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void startAttempt_quizClosed_throwsBadRequestException() {
        quiz.setClosesAt(Instant.now().minusSeconds(60));
        when(userRepository.findByEmail(student.getEmail())).thenReturn(Optional.of(student));
        when(quizRepository.findById(quiz.getId())).thenReturn(Optional.of(quiz));
        when(enrollmentService.isEnrolled(student.getId(), course.getId())).thenReturn(true);

        assertThatThrownBy(() -> quizAttemptService.startAttempt(quiz.getId(), student.getEmail()))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void submitAttempt_validAnswers_computesScoreLetterAndNotifies() {
        QuizAttempt attempt = QuizAttempt.builder()
                .quiz(quiz)
                .student(student)
                .attemptNumber(1)
                .startedAt(Instant.now().minusSeconds(60))
                .status(AttemptStatus.IN_PROGRESS)
                .build();
        attempt.setId(50L);

        when(userRepository.findByEmail(student.getEmail())).thenReturn(Optional.of(student));
        when(quizAttemptRepository.findById(50L)).thenReturn(Optional.of(attempt));
        when(quizAttemptRepository.save(any(QuizAttempt.class))).thenAnswer(inv -> inv.getArgument(0));

        AttemptResultResponse result = quizAttemptService.submitAttempt(
                50L, Map.of(100L, Set.of(101L)), student.getEmail());

        assertThat(result.score()).isEqualTo(10.0);
        assertThat(result.percentage()).isEqualTo(100.0);
        assertThat(result.letterGrade()).isEqualTo("A+");
        assertThat(result.status()).isEqualTo(AttemptStatus.SUBMITTED);
        verify(notificationService).notifyUsers(eq(List.of(student)), any(), any());
    }

    @Test
    void getMyAttempts_openQuiz_returnsOwnAttemptsWithoutRevealingAnswers() {
        QuizAttempt attempt = QuizAttempt.builder()
                .quiz(quiz)
                .student(student)
                .attemptNumber(1)
                .startedAt(Instant.now().minusSeconds(600))
                .status(AttemptStatus.SUBMITTED)
                .score(10.0)
                .build();
        attempt.setId(60L);

        when(userRepository.findByEmail(student.getEmail())).thenReturn(Optional.of(student));
        when(quizRepository.findById(20L)).thenReturn(Optional.of(quiz));
        when(enrollmentService.isEnrolled(5L, 10L)).thenReturn(true);
        when(quizAttemptRepository.findByQuizIdAndStudentIdOrderByStartedAtDesc(20L, 5L))
                .thenReturn(List.of(attempt));

        List<AttemptResultResponse> attempts = quizAttemptService.getMyAttempts(20L, student.getEmail());

        assertThat(attempts).hasSize(1);
        assertThat(attempts.getFirst().attemptId()).isEqualTo(60L);
        assertThat(attempts.getFirst().answersRevealed()).isFalse();
    }

    @Test
    void getMyAttempts_notEnrolled_throwsForbiddenOperationException() {
        when(userRepository.findByEmail(student.getEmail())).thenReturn(Optional.of(student));
        when(quizRepository.findById(20L)).thenReturn(Optional.of(quiz));
        when(enrollmentService.isEnrolled(5L, 10L)).thenReturn(false);

        assertThatThrownBy(() -> quizAttemptService.getMyAttempts(20L, student.getEmail()))
                .isInstanceOf(ForbiddenOperationException.class);
    }

    @Test
    void submitAttempt_afterGracePeriod_marksExpiredAndThrowsBadRequest() {
        QuizAttempt attempt = QuizAttempt.builder()
                .quiz(quiz)
                .student(student)
                .attemptNumber(1)
                .startedAt(Instant.now().minusSeconds(30 * 60L + 60L))
                .status(AttemptStatus.IN_PROGRESS)
                .build();
        attempt.setId(51L);

        when(userRepository.findByEmail(student.getEmail())).thenReturn(Optional.of(student));
        when(quizAttemptRepository.findById(51L)).thenReturn(Optional.of(attempt));
        when(quizAttemptRepository.save(any(QuizAttempt.class))).thenAnswer(inv -> inv.getArgument(0));

        assertThatThrownBy(() -> quizAttemptService.submitAttempt(
                51L, Map.of(100L, Set.of(101L)), student.getEmail()))
                .isInstanceOf(BadRequestException.class);

        assertThat(attempt.getStatus()).isEqualTo(AttemptStatus.EXPIRED);
        assertThat(attempt.getScore()).isEqualTo(10.0);
    }
}
