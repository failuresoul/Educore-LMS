package com.educore.lms.progress;

import com.educore.lms.assignment.Assignment;
import com.educore.lms.assignment.AssignmentRepository;
import com.educore.lms.common.util.GradeScale;
import com.educore.lms.course.Course;
import com.educore.lms.course.CourseRepository;
import com.educore.lms.enrollment.Enrollment;
import com.educore.lms.enrollment.EnrollmentRepository;
import com.educore.lms.enrollment.EnrollmentService;
import com.educore.lms.enrollment.EnrollmentStatus;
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
import com.educore.lms.user.User;
import com.educore.lms.user.UserRepository;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProgressServiceTest {

    @Mock
    private EnrollmentRepository enrollmentRepository;

    @Mock
    private EnrollmentService enrollmentService;

    @Mock
    private CourseRepository courseRepository;

    @Mock
    private AssignmentRepository assignmentRepository;

    @Mock
    private SubmissionRepository submissionRepository;

    @Mock
    private QuizRepository quizRepository;

    @Mock
    private QuizAttemptRepository quizAttemptRepository;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private ProgressService progressService;

    private User student;
    private Course course;
    private Enrollment enrollment;

    @BeforeEach
    void setUp() {
        student = User.builder()
                .fullName("Student Progress")
                .email("student@educore.local")
                .password("encoded")
                .roles(Set.of(Role.builder().name(RoleName.STUDENT).build()))
                .build();
        student.setId(1L);

        course = Course.builder()
                .code("CSE3101")
                .title("Design Patterns")
                .credit(3.0)
                .published(true)
                .build();
        course.setId(10L);

        enrollment = Enrollment.builder()
                .student(student)
                .course(course)
                .status(EnrollmentStatus.ACTIVE)
                .enrolledAt(Instant.now().minus(14, ChronoUnit.DAYS))
                .build();
    }

    @Test
    void getStudentProgress_noEnrollments_returnsEmptyProgress() {
        when(userRepository.findByEmail(student.getEmail())).thenReturn(Optional.of(student));
        when(enrollmentRepository.findByStudentIdAndStatus(student.getId(), EnrollmentStatus.ACTIVE))
                .thenReturn(List.of());

        StudentProgressResponse response = progressService.getStudentProgress(student.getEmail());

        assertThat(response.courses()).isEmpty();
        assertThat(response.pendingTasks()).isEmpty();
        assertThat(response.overallCgpa()).isEqualTo(0.0);
        assertThat(response.overallLetterGrade()).isEqualTo("N/A");
    }

    @Test
    void getStudentProgress_weightedOverallPercent_computesSixtyFortySplit() {
        Assignment a1 = assignment(100L, "A1", 100.0, Instant.now().plus(2, ChronoUnit.DAYS));
        Submission s1 = Submission.builder()
                .assignment(a1)
                .student(student)
                .status(SubmissionStatus.GRADED)
                .marksObtained(80.0)
                .finalMarks(80.0)
                .build();

        Quiz q1 = quiz(200L, "Q1", Instant.now().minus(1, ChronoUnit.DAYS), Instant.now().plus(2, ChronoUnit.DAYS));
        QuizAttempt lowAttempt = QuizAttempt.builder()
                .quiz(q1).student(student).attemptNumber(1).percentage(50.0).status(AttemptStatus.SUBMITTED).build();
        QuizAttempt bestAttempt = QuizAttempt.builder()
                .quiz(q1).student(student).attemptNumber(2).percentage(90.0).status(AttemptStatus.SUBMITTED).build();

        mockSingleCourseData(List.of(a1), List.of(s1), List.of(q1), List.of(lowAttempt, bestAttempt));

        StudentProgressResponse response = progressService.getStudentProgress(student.getEmail());

        CourseProgress cp = response.courses().getFirst();
        // 80 * 0.60 + 90 * 0.40 = 48 + 36 = 84.0
        assertThat(cp.averageAssignmentPercent()).isCloseTo(80.0, within(0.01));
        assertThat(cp.averageQuizPercent()).isCloseTo(90.0, within(0.01));
        assertThat(cp.overallPercent()).isCloseTo(84.0, within(0.01));
    }

    @Test
    void getStudentProgress_completionPercent_computesSubmittedAndAttemptedOverTotal() {
        Assignment a1 = assignment(100L, "A1", 100.0, Instant.now().plus(2, ChronoUnit.DAYS));
        Assignment a2 = assignment(101L, "A2", 100.0, Instant.now().plus(4, ChronoUnit.DAYS));
        Submission s1 = Submission.builder()
                .assignment(a1).student(student).status(SubmissionStatus.SUBMITTED).build();

        Quiz q1 = quiz(200L, "Q1", Instant.now().minus(1, ChronoUnit.DAYS), Instant.now().plus(2, ChronoUnit.DAYS));
        Quiz q2 = quiz(201L, "Q2", Instant.now().minus(1, ChronoUnit.DAYS), Instant.now().plus(3, ChronoUnit.DAYS));
        QuizAttempt attempt1 = QuizAttempt.builder()
                .quiz(q1).student(student).attemptNumber(1).percentage(70.0).status(AttemptStatus.SUBMITTED).build();

        mockSingleCourseData(List.of(a1, a2), List.of(s1), List.of(q1, q2), List.of(attempt1));

        StudentProgressResponse response = progressService.getStudentProgress(student.getEmail());

        CourseProgress cp = response.courses().getFirst();
        // 1 submitted + 1 attempted out of 4 published items = 50.0%
        assertThat(cp.completionPercent()).isCloseTo(50.0, within(0.01));
    }

    @Test
    void getStudentProgress_unsubmittedPastDueAssignment_setsOverdueFlagTrue() {
        Assignment overdueAssignment = assignment(100L, "Past Due", 50.0, Instant.now().minus(1, ChronoUnit.DAYS));
        Assignment upcomingAssignment = assignment(101L, "Upcoming", 50.0, Instant.now().plus(2, ChronoUnit.DAYS));

        mockSingleCourseData(List.of(overdueAssignment, upcomingAssignment), List.of(), List.of(), List.of());

        StudentProgressResponse response = progressService.getStudentProgress(student.getEmail());

        assertThat(response.pendingTasks()).hasSize(2);
        assertThat(response.pendingTasks().get(0).title()).isEqualTo("Past Due");
        assertThat(response.pendingTasks().get(0).overdue()).isTrue();
        assertThat(response.pendingTasks().get(1).title()).isEqualTo("Upcoming");
        assertThat(response.pendingTasks().get(1).overdue()).isFalse();
    }

    @Test
    void getStudentProgress_letterGrade_matchesGradeScale() {
        Assignment a1 = assignment(100L, "A1", 100.0, Instant.now().plus(2, ChronoUnit.DAYS));
        Submission s1 = Submission.builder()
                .assignment(a1).student(student).status(SubmissionStatus.GRADED)
                .marksObtained(75.0).finalMarks(75.0).build();
        Quiz q1 = quiz(200L, "Q1", Instant.now().minus(1, ChronoUnit.DAYS), Instant.now().plus(2, ChronoUnit.DAYS));
        QuizAttempt qa1 = QuizAttempt.builder()
                .quiz(q1).student(student).attemptNumber(1).percentage(75.0).status(AttemptStatus.SUBMITTED).build();

        mockSingleCourseData(List.of(a1), List.of(s1), List.of(q1), List.of(qa1));

        StudentProgressResponse response = progressService.getStudentProgress(student.getEmail());

        CourseProgress cp = response.courses().getFirst();
        assertThat(cp.overallPercent()).isCloseTo(75.0, within(0.01));
        assertThat(cp.letterGrade()).isEqualTo(GradeScale.INSTANCE.letterFor(75.0));
        assertThat(cp.gradePoint()).isEqualTo(GradeScale.INSTANCE.gradePointFor(75.0));
    }

    private void mockSingleCourseData(
            List<Assignment> assignments,
            List<Submission> submissions,
            List<Quiz> quizzes,
            List<QuizAttempt> attempts
    ) {
        when(userRepository.findByEmail(student.getEmail())).thenReturn(Optional.of(student));
        when(enrollmentRepository.findByStudentIdAndStatus(student.getId(), EnrollmentStatus.ACTIVE))
                .thenReturn(List.of(enrollment));
        when(assignmentRepository.findByCourseIdAndPublishedTrueOrderByDueAtAsc(course.getId()))
                .thenReturn(assignments);
        when(submissionRepository.findByStudentIdAndAssignmentCourseId(student.getId(), course.getId()))
                .thenReturn(submissions);
        when(quizRepository.findByCourseIdAndPublishedTrueOrderByCreatedAtDesc(course.getId()))
                .thenReturn(quizzes);
        when(quizAttemptRepository.findByStudentIdAndQuizCourseId(student.getId(), course.getId()))
                .thenReturn(attempts);
    }

    private Assignment assignment(Long id, String title, double maxMarks, Instant dueAt) {
        Assignment a = Assignment.builder()
                .title(title)
                .course(course)
                .maxMarks(maxMarks)
                .dueAt(dueAt)
                .published(true)
                .build();
        a.setId(id);
        return a;
    }

    private Quiz quiz(Long id, String title, Instant opensAt, Instant closesAt) {
        Quiz q = Quiz.builder()
                .title(title)
                .course(course)
                .opensAt(opensAt)
                .closesAt(closesAt)
                .published(true)
                .build();
        q.setId(id);
        return q;
    }
}
