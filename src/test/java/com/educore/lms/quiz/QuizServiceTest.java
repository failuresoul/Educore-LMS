package com.educore.lms.quiz;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.educore.lms.common.exception.BadRequestException;
import com.educore.lms.common.exception.ForbiddenOperationException;
import com.educore.lms.course.Course;
import com.educore.lms.course.CourseRepository;
import com.educore.lms.enrollment.Enrollment;
import com.educore.lms.enrollment.EnrollmentRepository;
import com.educore.lms.enrollment.EnrollmentStatus;
import com.educore.lms.notification.ChannelType;
import com.educore.lms.notification.NotificationService;
import com.educore.lms.user.Role;
import com.educore.lms.user.RoleName;
import com.educore.lms.user.User;
import com.educore.lms.user.UserRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class QuizServiceTest {

    @Mock
    private QuizRepository quizRepository;

    @Mock
    private QuestionRepository questionRepository;

    @Mock
    private CourseRepository courseRepository;

    @Mock
    private EnrollmentRepository enrollmentRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private NotificationService notificationService;

    private QuizMapper quizMapper;
    private QuizService quizService;

    private User ownerTeacher;
    private User otherTeacher;
    private User enrolledStudent;
    private User unenrolledStudent;
    private Course course;

    @BeforeEach
    void setUp() {
        quizMapper = new QuizMapper();
        quizService = new QuizService(
                quizRepository,
                questionRepository,
                courseRepository,
                enrollmentRepository,
                userRepository,
                notificationService,
                quizMapper
        );

        Role teacherRole = Role.builder().name(RoleName.TEACHER).build();
        teacherRole.setId(2L);
        Role studentRole = Role.builder().name(RoleName.STUDENT).build();
        studentRole.setId(3L);

        ownerTeacher = User.builder()
                .fullName("Prof. Ada Lovelace")
                .email("ada@educore.edu")
                .password("encoded")
                .roles(Set.of(teacherRole))
                .build();
        ownerTeacher.setId(10L);

        otherTeacher = User.builder()
                .fullName("Prof. Grace Hopper")
                .email("grace@educore.edu")
                .password("encoded")
                .roles(Set.of(teacherRole))
                .build();
        otherTeacher.setId(20L);

        enrolledStudent = User.builder()
                .fullName("Alice Student")
                .email("alice@educore.edu")
                .password("encoded")
                .roles(Set.of(studentRole))
                .build();
        enrolledStudent.setId(30L);

        unenrolledStudent = User.builder()
                .fullName("Bob Outsider")
                .email("bob@educore.edu")
                .password("encoded")
                .roles(Set.of(studentRole))
                .build();
        unenrolledStudent.setId(40L);

        course = Course.builder()
                .code("CSE3200")
                .title("Design Patterns")
                .credit(3.0)
                .published(true)
                .teacher(ownerTeacher)
                .build();
        course.setId(100L);
    }

    @Test
    void createQuiz_byOwner_createsAndReturnsQuizTeacherView() {
        Instant opensAt = Instant.parse("2026-12-10T09:00:00Z");
        Instant closesAt = Instant.parse("2026-12-10T11:00:00Z");
        QuizRequest request = new QuizRequest(
                "Midterm Quiz",
                "Answer all questions.",
                opensAt,
                closesAt,
                45,
                2,
                true
        );

        when(courseRepository.findById(100L)).thenReturn(Optional.of(course));
        when(userRepository.findByEmail("ada@educore.edu")).thenReturn(Optional.of(ownerTeacher));
        when(quizRepository.save(any(Quiz.class))).thenAnswer(invocation -> {
            Quiz saved = invocation.getArgument(0);
            saved.setId(200L);
            return saved;
        });

        QuizTeacherView view = quizService.createQuiz(100L, request, "ada@educore.edu");

        assertThat(view.id()).isEqualTo(200L);
        assertThat(view.courseId()).isEqualTo(100L);
        assertThat(view.title()).isEqualTo("Midterm Quiz");
        assertThat(view.timeLimitMinutes()).isEqualTo(45);
        assertThat(view.maxAttempts()).isEqualTo(2);
        assertThat(view.shuffleQuestions()).isTrue();
        assertThat(view.published()).isFalse();
        assertThat(view.totalMarks()).isZero();
        verify(quizRepository).save(any(Quiz.class));
    }

    @Test
    void createQuiz_byOtherTeacher_throwsForbiddenOperationException() {
        QuizRequest request = new QuizRequest(
                "Unauthorized Quiz",
                "Instructions",
                Instant.parse("2026-12-10T09:00:00Z"),
                Instant.parse("2026-12-10T10:00:00Z"),
                30,
                1,
                false
        );

        when(courseRepository.findById(100L)).thenReturn(Optional.of(course));
        when(userRepository.findByEmail("grace@educore.edu")).thenReturn(Optional.of(otherTeacher));

        assertThatThrownBy(() -> quizService.createQuiz(100L, request, "grace@educore.edu"))
                .isInstanceOf(ForbiddenOperationException.class)
                .hasMessageContaining("not authorized");

        verify(quizRepository, never()).save(any(Quiz.class));
    }

    @Test
    void addQuestion_singleChoiceWithTwoCorrect_throwsBadRequestException() {
        Quiz quiz = Quiz.builder().title("Quiz 1").course(course).build();
        quiz.setId(200L);

        QuestionRequest invalidRequest = new QuestionRequest(
                "Which pattern converts an incompatible interface?",
                QuestionType.SINGLE_CHOICE,
                5.0,
                1,
                List.of(
                        new QuestionOptionRequest("Adapter", true, 1),
                        new QuestionOptionRequest("Wrapper", true, 2),
                        new QuestionOptionRequest("Singleton", false, 3)
                )
        );

        when(quizRepository.findById(200L)).thenReturn(Optional.of(quiz));
        when(userRepository.findByEmail("ada@educore.edu")).thenReturn(Optional.of(ownerTeacher));

        assertThatThrownBy(() -> quizService.addQuestion(200L, invalidRequest, "ada@educore.edu"))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("exactly one correct option");

        verify(questionRepository, never()).save(any(Question.class));
    }

    @Test
    void getQuizById_enrolledStudent_returnsQuizStudentViewWithoutCorrectFlags() {
        Quiz quiz = Quiz.builder()
                .title("Pattern Quiz")
                .course(course)
                .published(true)
                .maxAttempts(1)
                .build();
        quiz.setId(200L);

        Question question = Question.builder()
                .text("What is Singleton?")
                .type(QuestionType.SINGLE_CHOICE)
                .marks(10.0)
                .position(1)
                .build();
        question.setId(300L);

        QuestionOption opt1 = QuestionOption.builder().text("Single instance").correct(true).position(1).build();
        opt1.setId(401L);
        QuestionOption opt2 = QuestionOption.builder().text("Multiple instances").correct(false).position(2).build();
        opt2.setId(402L);
        question.addOption(opt1);
        question.addOption(opt2);
        quiz.addQuestion(question);

        when(quizRepository.findById(200L)).thenReturn(Optional.of(quiz));
        when(userRepository.findByEmail("alice@educore.edu")).thenReturn(Optional.of(enrolledStudent));
        when(enrollmentRepository.existsByStudentIdAndCourseIdAndStatus(30L, 100L, EnrollmentStatus.ACTIVE))
                .thenReturn(true);

        QuizView result = quizService.getQuizById(200L, "alice@educore.edu");

        assertThat(result).isInstanceOf(QuizStudentView.class);
        QuizStudentView studentView = (QuizStudentView) result;
        assertThat(studentView.totalMarks()).isEqualTo(10.0);
        assertThat(studentView.questions()).hasSize(1);
        List<OptionStudentView> options = studentView.questions().getFirst().options();
        assertThat(options).hasSize(2);
        assertThat(options).extracting(OptionStudentView::text)
                .containsExactly("Single instance", "Multiple instances");
        assertThat(OptionStudentView.class.getRecordComponents())
                .extracting(component -> component.getName())
                .doesNotContain("correct");
    }

    @Test
    void publishQuiz_zeroQuestions_throwsBadRequestException() {
        Quiz emptyQuiz = Quiz.builder()
                .title("Empty Quiz")
                .course(course)
                .published(false)
                .build();
        emptyQuiz.setId(200L);

        when(quizRepository.findById(200L)).thenReturn(Optional.of(emptyQuiz));
        when(userRepository.findByEmail("ada@educore.edu")).thenReturn(Optional.of(ownerTeacher));

        assertThatThrownBy(() -> quizService.publishQuiz(200L, true, "ada@educore.edu"))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("zero questions");

        verify(quizRepository, never()).save(any(Quiz.class));
        verify(notificationService, never()).notifyUsers(any(), any(), any());
    }

    @Test
    void publishQuiz_withQuestions_publishesAndNotifiesEnrolledStudents() {
        Quiz quiz = Quiz.builder()
                .title("Bridge Quiz")
                .course(course)
                .opensAt(Instant.parse("2026-12-12T08:00:00Z"))
                .published(false)
                .build();
        quiz.setId(200L);

        Question q = Question.builder().text("Q1").type(QuestionType.TRUE_FALSE).marks(5.0).position(1).build();
        quiz.addQuestion(q);

        Enrollment enrollment = Enrollment.builder()
                .student(enrolledStudent)
                .course(course)
                .status(EnrollmentStatus.ACTIVE)
                .build();

        when(quizRepository.findById(200L)).thenReturn(Optional.of(quiz));
        when(userRepository.findByEmail("ada@educore.edu")).thenReturn(Optional.of(ownerTeacher));
        when(quizRepository.save(any(Quiz.class))).thenAnswer(inv -> inv.getArgument(0));
        when(enrollmentRepository.findByCourseIdAndStatus(100L, EnrollmentStatus.ACTIVE))
                .thenReturn(List.of(enrollment));

        QuizTeacherView view = quizService.publishQuiz(200L, true, "ada@educore.edu");

        assertThat(view.published()).isTrue();
        assertThat(view.totalMarks()).isEqualTo(5.0);
        verify(notificationService).notifyUsers(
                eq(List.of(enrolledStudent)),
                any(),
                eq(Set.of(ChannelType.IN_APP, ChannelType.EMAIL))
        );
    }

    @Test
    void createQuiz_closesAtBeforeOpensAt_throwsBadRequestException() {
        Instant opensAt = Instant.parse("2026-12-10T12:00:00Z");
        Instant closesAt = Instant.parse("2026-12-10T11:00:00Z");
        QuizRequest request = new QuizRequest("Invalid Window", null, opensAt, closesAt, 30, 1, false);

        when(courseRepository.findById(100L)).thenReturn(Optional.of(course));
        when(userRepository.findByEmail("ada@educore.edu")).thenReturn(Optional.of(ownerTeacher));

        assertThatThrownBy(() -> quizService.createQuiz(100L, request, "ada@educore.edu"))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("closesAt must be after opensAt");
    }

    @Test
    void addQuestion_trueFalseWithThreeOptions_throwsBadRequestException() {
        Quiz quiz = Quiz.builder().title("Quiz 1").course(course).build();
        quiz.setId(200L);

        QuestionRequest invalidTrueFalse = new QuestionRequest(
                "Java is compiled to bytecode.",
                QuestionType.TRUE_FALSE,
                2.0,
                1,
                List.of(
                        new QuestionOptionRequest("True", true, 1),
                        new QuestionOptionRequest("False", false, 2),
                        new QuestionOptionRequest("Maybe", false, 3)
                )
        );

        when(quizRepository.findById(200L)).thenReturn(Optional.of(quiz));
        when(userRepository.findByEmail("ada@educore.edu")).thenReturn(Optional.of(ownerTeacher));

        assertThatThrownBy(() -> quizService.addQuestion(200L, invalidTrueFalse, "ada@educore.edu"))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("exactly 2 options");
    }

    @Test
    void getQuizById_unenrolledStudent_throwsForbiddenOperationException() {
        Quiz quiz = Quiz.builder().title("Published Quiz").course(course).published(true).build();
        quiz.setId(200L);

        when(quizRepository.findById(200L)).thenReturn(Optional.of(quiz));
        when(userRepository.findByEmail("bob@educore.edu")).thenReturn(Optional.of(unenrolledStudent));
        when(enrollmentRepository.existsByStudentIdAndCourseIdAndStatus(40L, 100L, EnrollmentStatus.ACTIVE))
                .thenReturn(false);

        assertThatThrownBy(() -> quizService.getQuizById(200L, "bob@educore.edu"))
                .isInstanceOf(ForbiddenOperationException.class)
                .hasMessageContaining("enrolled");
    }
}
