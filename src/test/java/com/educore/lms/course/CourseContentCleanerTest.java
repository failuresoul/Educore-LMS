package com.educore.lms.course;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.educore.lms.assignment.Assignment;
import com.educore.lms.assignment.AssignmentRepository;
import com.educore.lms.common.exception.FileStorageException;
import com.educore.lms.enrollment.Enrollment;
import com.educore.lms.enrollment.EnrollmentRepository;
import com.educore.lms.forum.ForumThread;
import com.educore.lms.forum.ForumThreadRepository;
import com.educore.lms.material.Material;
import com.educore.lms.material.MaterialRepository;
import com.educore.lms.notice.Notice;
import com.educore.lms.notice.NoticeRepository;
import com.educore.lms.quiz.Quiz;
import com.educore.lms.quiz.QuizAttempt;
import com.educore.lms.quiz.QuizAttemptRepository;
import com.educore.lms.quiz.QuizRepository;
import com.educore.lms.storage.StorageService;
import com.educore.lms.submission.Submission;
import com.educore.lms.submission.SubmissionRepository;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@ExtendWith(MockitoExtension.class)
class CourseContentCleanerTest {

    @Mock
    private CourseRepository courseRepository;
    @Mock
    private CourseModuleRepository courseModuleRepository;
    @Mock
    private MaterialRepository materialRepository;
    @Mock
    private AssignmentRepository assignmentRepository;
    @Mock
    private SubmissionRepository submissionRepository;
    @Mock
    private QuizRepository quizRepository;
    @Mock
    private QuizAttemptRepository quizAttemptRepository;
    @Mock
    private ForumThreadRepository forumThreadRepository;
    @Mock
    private NoticeRepository noticeRepository;
    @Mock
    private EnrollmentRepository enrollmentRepository;
    @Mock
    private StorageService storageService;

    @InjectMocks
    private CourseContentCleaner cleaner;

    private Course course;
    private CourseModule module;

    @BeforeEach
    void setUp() {
        course = Course.builder().code("CSE3220").title("SE Lab").build();
        course.setId(10L);

        module = CourseModule.builder().title("Week 1").position(1).course(course).build();
        module.setId(20L);
    }

    @Test
    void deleteCourse_deletesAllChildrenBeforeCourse() {
        List<Submission> submissions = List.of(Submission.builder().storageKey("sub/1.pdf").build());
        List<Assignment> assignments = List.of(Assignment.builder().title("A1").build());
        List<QuizAttempt> attempts = List.of(QuizAttempt.builder().build());
        List<Quiz> quizzes = List.of(Quiz.builder().title("Q1").build());
        List<ForumThread> threads = List.of(ForumThread.builder().title("T1").build());
        List<Notice> notices = List.of(Notice.builder().title("N1").build());
        List<Enrollment> enrollments = List.of(Enrollment.builder().build());
        List<Material> materials = List.of(Material.builder().title("M1").storageKey("mat/1.pdf").build());

        when(submissionRepository.findByAssignmentCourseId(10L)).thenReturn(submissions);
        when(assignmentRepository.findByCourseIdOrderByDueAtAsc(10L)).thenReturn(assignments);
        when(quizAttemptRepository.findByQuizCourseId(10L)).thenReturn(attempts);
        when(quizRepository.findByCourseIdOrderByCreatedAtDesc(10L)).thenReturn(quizzes);
        when(forumThreadRepository.findByCourseId(10L)).thenReturn(threads);
        when(noticeRepository.findByCourseId(10L)).thenReturn(notices);
        when(enrollmentRepository.findByCourseId(10L)).thenReturn(enrollments);
        when(courseModuleRepository.findByCourseIdOrderByPositionAsc(10L)).thenReturn(List.of(module));
        when(materialRepository.findByModuleIdOrderByCreatedAtAsc(20L)).thenReturn(materials);

        cleaner.deleteCourse(course);

        InOrder order = inOrder(
                submissionRepository,
                assignmentRepository,
                quizAttemptRepository,
                quizRepository,
                forumThreadRepository,
                noticeRepository,
                enrollmentRepository,
                materialRepository,
                courseRepository
        );
        order.verify(submissionRepository).deleteAll(submissions);
        order.verify(assignmentRepository).deleteAll(assignments);
        order.verify(quizAttemptRepository).deleteAll(attempts);
        order.verify(quizRepository).deleteAll(quizzes);
        order.verify(forumThreadRepository).deleteAll(threads);
        order.verify(noticeRepository).deleteAll(notices);
        order.verify(enrollmentRepository).deleteAll(enrollments);
        order.verify(materialRepository).deleteAll(materials);
        order.verify(materialRepository).flush();
        order.verify(courseRepository).delete(course);
    }

    @Test
    void deleteCourse_noActiveTransaction_collectsAllNonBlankStorageKeysAndDeletesImmediately() {
        Submission s1 = Submission.builder().storageKey("sub/a.pdf").build();
        Assignment a1 = Assignment.builder().title("A1").storageKey("assign/b.pdf").build();
        Assignment aNoFile = Assignment.builder().title("A2").storageKey("   ").build();
        Material m1 = Material.builder().title("M1").storageKey("mat/c.pdf").build();
        Material mLink = Material.builder().title("Link").storageKey(null).build();

        stubEmptyCourseRepositories();
        when(submissionRepository.findByAssignmentCourseId(10L)).thenReturn(List.of(s1));
        when(assignmentRepository.findByCourseIdOrderByDueAtAsc(10L)).thenReturn(List.of(a1, aNoFile));
        when(courseModuleRepository.findByCourseIdOrderByPositionAsc(10L)).thenReturn(List.of(module));
        when(materialRepository.findByModuleIdOrderByCreatedAtAsc(20L)).thenReturn(List.of(m1, mLink));

        cleaner.deleteCourse(course);

        verify(storageService, times(1)).delete("sub/a.pdf");
        verify(storageService, times(1)).delete("assign/b.pdf");
        verify(storageService, times(1)).delete("mat/c.pdf");
        verifyNoMoreInteractions(storageService);
    }

    @Test
    void deleteCourse_storageDeleteFails_logsAndContinuesDeletingRemainingFiles() {
        Submission s1 = Submission.builder().storageKey("key-1").build();
        Submission s2 = Submission.builder().storageKey("key-2").build();
        Material m1 = Material.builder().title("M1").storageKey("key-3").build();

        stubEmptyCourseRepositories();
        when(submissionRepository.findByAssignmentCourseId(10L)).thenReturn(List.of(s1, s2));
        when(courseModuleRepository.findByCourseIdOrderByPositionAsc(10L)).thenReturn(List.of(module));
        when(materialRepository.findByModuleIdOrderByCreatedAtAsc(20L)).thenReturn(List.of(m1));
        doThrow(new FileStorageException("disk error")).when(storageService).delete("key-1");

        assertThatCode(() -> cleaner.deleteCourse(course)).doesNotThrowAnyException();

        verify(storageService).delete("key-1");
        verify(storageService).delete("key-2");
        verify(storageService).delete("key-3");
        verify(courseRepository).delete(course);
    }

    @Test
    void deleteCourse_activeTransaction_defersStorageDeleteUntilAfterCommit() {
        Submission s1 = Submission.builder().storageKey("sub/tx.pdf").build();
        stubEmptyCourseRepositories();
        when(submissionRepository.findByAssignmentCourseId(10L)).thenReturn(List.of(s1));

        TransactionSynchronizationManager.initSynchronization();
        try {
            cleaner.deleteCourse(course);

            verifyNoInteractions(storageService);

            for (TransactionSynchronization sync : TransactionSynchronizationManager.getSynchronizations()) {
                sync.afterCommit();
            }

            verify(storageService).delete("sub/tx.pdf");
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void deleteCourse_noStorageKeys_neverCallsStorageService() {
        stubEmptyCourseRepositories();

        cleaner.deleteCourse(course);

        verify(courseRepository).delete(course);
        verifyNoInteractions(storageService);
    }

    private void stubEmptyCourseRepositories() {
        when(submissionRepository.findByAssignmentCourseId(10L)).thenReturn(List.of());
        when(assignmentRepository.findByCourseIdOrderByDueAtAsc(10L)).thenReturn(List.of());
        when(quizAttemptRepository.findByQuizCourseId(10L)).thenReturn(List.of());
        when(quizRepository.findByCourseIdOrderByCreatedAtDesc(10L)).thenReturn(List.of());
        when(forumThreadRepository.findByCourseId(10L)).thenReturn(List.of());
        when(noticeRepository.findByCourseId(10L)).thenReturn(List.of());
        when(enrollmentRepository.findByCourseId(10L)).thenReturn(List.of());
        when(courseModuleRepository.findByCourseIdOrderByPositionAsc(10L)).thenReturn(List.of());
    }
}
