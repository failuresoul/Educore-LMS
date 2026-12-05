package com.educore.lms.submission;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.educore.lms.assignment.Assignment;
import com.educore.lms.assignment.AssignmentRepository;
import com.educore.lms.common.exception.BadRequestException;
import com.educore.lms.common.exception.ForbiddenOperationException;
import com.educore.lms.course.Course;
import com.educore.lms.enrollment.EnrollmentRepository;
import com.educore.lms.enrollment.EnrollmentStatus;
import com.educore.lms.notification.ChannelType;
import com.educore.lms.notification.NotificationService;
import com.educore.lms.storage.StorageService;
import com.educore.lms.storage.StoredFile;
import com.educore.lms.user.Role;
import com.educore.lms.user.RoleName;
import com.educore.lms.user.User;
import com.educore.lms.user.UserRepository;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

@ExtendWith(MockitoExtension.class)
class SubmissionServiceTest {

    @Mock
    private SubmissionRepository submissionRepository;

    @Mock
    private AssignmentRepository assignmentRepository;

    @Mock
    private EnrollmentRepository enrollmentRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private StorageService storageService;

    @Mock
    private NotificationService notificationService;

    private SubmissionMapper submissionMapper;
    private SubmissionService submissionService;

    private User teacher;
    private User student;
    private Course course;
    private Assignment onTimeAssignment;

    @BeforeEach
    void setUp() {
        submissionMapper = new SubmissionMapper();
        submissionService = new SubmissionService(
                submissionRepository,
                assignmentRepository,
                enrollmentRepository,
                userRepository,
                storageService,
                notificationService,
                submissionMapper,
                new SimpleMeterRegistry()
        );

        Role teacherRole = Role.builder().name(RoleName.TEACHER).build();
        teacherRole.setId(2L);
        Role studentRole = Role.builder().name(RoleName.STUDENT).build();
        studentRole.setId(3L);

        teacher = User.builder()
                .fullName("Prof. Alan Turing")
                .email("turing@educore.edu")
                .password("encoded")
                .roles(Set.of(teacherRole))
                .build();
        teacher.setId(10L);

        student = User.builder()
                .fullName("Alice Student")
                .email("alice@educore.edu")
                .password("encoded")
                .roles(Set.of(studentRole))
                .build();
        student.setId(20L);

        course = Course.builder()
                .code("CSE3210")
                .title("Software Engineering")
                .credit(3.0)
                .published(true)
                .teacher(teacher)
                .build();
        course.setId(100L);

        onTimeAssignment = Assignment.builder()
                .title("Design Doc")
                .course(course)
                .dueAt(Instant.now().plus(2, ChronoUnit.DAYS))
                .maxMarks(100.0)
                .allowLateSubmission(false)
                .latePenaltyPercent(20.0)
                .published(true)
                .build();
        onTimeAssignment.setId(200L);
    }

    @Test
    void submit_onTime_savesSubmissionWithLateFalse() {
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "design.pdf",
                "application/pdf",
                "pdf-data".getBytes(StandardCharsets.UTF_8)
        );
        StoredFile storedFile = new StoredFile(
                "submissions/assignment-200/uuid_design.pdf",
                "design.pdf",
                "application/pdf",
                8L,
                "/uploads/submissions/assignment-200/uuid_design.pdf"
        );

        when(assignmentRepository.findById(200L)).thenReturn(Optional.of(onTimeAssignment));
        when(userRepository.findByEmail("alice@educore.edu")).thenReturn(Optional.of(student));
        when(enrollmentRepository.existsByStudentIdAndCourseIdAndStatus(20L, 100L, EnrollmentStatus.ACTIVE))
                .thenReturn(true);
        when(submissionRepository.findByAssignmentIdAndStudentId(200L, 20L)).thenReturn(Optional.empty());
        when(storageService.store(file, "submissions/assignment-200")).thenReturn(storedFile);
        when(submissionRepository.save(any(Submission.class))).thenAnswer(inv -> {
            Submission saved = inv.getArgument(0);
            saved.setId(300L);
            return saved;
        });

        SubmissionResponse response = submissionService.submit(200L, file, "alice@educore.edu");

        assertThat(response.id()).isEqualTo(300L);
        assertThat(response.late()).isFalse();
        assertThat(response.status()).isEqualTo(SubmissionStatus.SUBMITTED);
        assertThat(response.originalFileName()).isEqualTo("design.pdf");
        verify(submissionRepository).save(any(Submission.class));
    }

    @Test
    void submit_lateAllowed_savesSubmissionWithLateTrue() {
        Assignment lateAllowedAssignment = Assignment.builder()
                .title("Late Friendly Assignment")
                .course(course)
                .dueAt(Instant.now().minus(3, ChronoUnit.HOURS))
                .maxMarks(100.0)
                .allowLateSubmission(true)
                .latePenaltyPercent(10.0)
                .published(true)
                .build();
        lateAllowedAssignment.setId(201L);

        MockMultipartFile file = new MockMultipartFile(
                "file",
                "late-solution.pdf",
                "application/pdf",
                "late-pdf".getBytes(StandardCharsets.UTF_8)
        );
        StoredFile storedFile = new StoredFile(
                "submissions/assignment-201/uuid_late.pdf",
                "late-solution.pdf",
                "application/pdf",
                8L,
                "/uploads/submissions/assignment-201/uuid_late.pdf"
        );

        when(assignmentRepository.findById(201L)).thenReturn(Optional.of(lateAllowedAssignment));
        when(userRepository.findByEmail("alice@educore.edu")).thenReturn(Optional.of(student));
        when(enrollmentRepository.existsByStudentIdAndCourseIdAndStatus(20L, 100L, EnrollmentStatus.ACTIVE))
                .thenReturn(true);
        when(submissionRepository.findByAssignmentIdAndStudentId(201L, 20L)).thenReturn(Optional.empty());
        when(storageService.store(file, "submissions/assignment-201")).thenReturn(storedFile);
        when(submissionRepository.save(any(Submission.class))).thenAnswer(inv -> {
            Submission saved = inv.getArgument(0);
            saved.setId(301L);
            return saved;
        });

        SubmissionResponse response = submissionService.submit(201L, file, "alice@educore.edu");

        assertThat(response.late()).isTrue();
        assertThat(response.status()).isEqualTo(SubmissionStatus.SUBMITTED);
    }

    @Test
    void submit_lateNotAllowed_throwsBadRequestException() {
        Assignment strictAssignment = Assignment.builder()
                .title("Strict Deadline Assignment")
                .course(course)
                .dueAt(Instant.now().minus(1, ChronoUnit.HOURS))
                .maxMarks(100.0)
                .allowLateSubmission(false)
                .published(true)
                .build();
        strictAssignment.setId(202L);

        MockMultipartFile file = new MockMultipartFile(
                "file",
                "solution.pdf",
                "application/pdf",
                "pdf".getBytes(StandardCharsets.UTF_8)
        );

        when(assignmentRepository.findById(202L)).thenReturn(Optional.of(strictAssignment));
        when(userRepository.findByEmail("alice@educore.edu")).thenReturn(Optional.of(student));
        when(enrollmentRepository.existsByStudentIdAndCourseIdAndStatus(20L, 100L, EnrollmentStatus.ACTIVE))
                .thenReturn(true);

        assertThatThrownBy(() -> submissionService.submit(202L, file, "alice@educore.edu"))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("deadline has passed");

        verify(storageService, never()).store(any(), any());
        verify(submissionRepository, never()).save(any());
    }

    @Test
    void submit_notEnrolled_throwsForbiddenOperationException() {
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "solution.pdf",
                "application/pdf",
                "pdf".getBytes(StandardCharsets.UTF_8)
        );

        when(assignmentRepository.findById(200L)).thenReturn(Optional.of(onTimeAssignment));
        when(userRepository.findByEmail("alice@educore.edu")).thenReturn(Optional.of(student));
        when(enrollmentRepository.existsByStudentIdAndCourseIdAndStatus(20L, 100L, EnrollmentStatus.ACTIVE))
                .thenReturn(false);

        assertThatThrownBy(() -> submissionService.submit(200L, file, "alice@educore.edu"))
                .isInstanceOf(ForbiddenOperationException.class)
                .hasMessageContaining("enrolled");

        verify(storageService, never()).store(any(), any());
    }

    @Test
    void submit_resubmitBeforeDeadline_replacesFileAndDeletesOldFile() {
        Submission existing = Submission.builder()
                .assignment(onTimeAssignment)
                .student(student)
                .storageKey("submissions/assignment-200/old_file.pdf")
                .originalFileName("v1.pdf")
                .contentType("application/pdf")
                .submittedAt(Instant.now().minus(1, ChronoUnit.HOURS))
                .late(false)
                .status(SubmissionStatus.SUBMITTED)
                .build();
        existing.setId(305L);

        MockMultipartFile newFile = new MockMultipartFile(
                "file",
                "v2.pdf",
                "application/pdf",
                "new-pdf-content".getBytes(StandardCharsets.UTF_8)
        );
        StoredFile newStoredFile = new StoredFile(
                "submissions/assignment-200/new_file.pdf",
                "v2.pdf",
                "application/pdf",
                15L,
                "/uploads/submissions/assignment-200/new_file.pdf"
        );

        when(assignmentRepository.findById(200L)).thenReturn(Optional.of(onTimeAssignment));
        when(userRepository.findByEmail("alice@educore.edu")).thenReturn(Optional.of(student));
        when(enrollmentRepository.existsByStudentIdAndCourseIdAndStatus(20L, 100L, EnrollmentStatus.ACTIVE))
                .thenReturn(true);
        when(submissionRepository.findByAssignmentIdAndStudentId(200L, 20L)).thenReturn(Optional.of(existing));
        when(storageService.store(newFile, "submissions/assignment-200")).thenReturn(newStoredFile);
        when(submissionRepository.save(any(Submission.class))).thenAnswer(inv -> inv.getArgument(0));

        SubmissionResponse response = submissionService.submit(200L, newFile, "alice@educore.edu");

        verify(storageService).store(newFile, "submissions/assignment-200");
        verify(storageService).delete("submissions/assignment-200/old_file.pdf");
        assertThat(response.id()).isEqualTo(305L);
        assertThat(response.originalFileName()).isEqualTo("v2.pdf");
        assertThat(existing.getStorageKey()).isEqualTo("submissions/assignment-200/new_file.pdf");
    }

    @Test
    void gradeSubmission_lateSubmission_appliesPenaltyComputesLetterAndNotifiesStudent() {
        Assignment penalizedAssignment = Assignment.builder()
                .title("Final Project")
                .course(course)
                .dueAt(Instant.now().minus(1, ChronoUnit.DAYS))
                .maxMarks(100.0)
                .allowLateSubmission(true)
                .latePenaltyPercent(10.0)
                .published(true)
                .build();
        penalizedAssignment.setId(210L);

        Submission lateSubmission = Submission.builder()
                .assignment(penalizedAssignment)
                .student(student)
                .storageKey("submissions/assignment-210/project.zip")
                .originalFileName("project.zip")
                .submittedAt(Instant.now())
                .late(true)
                .status(SubmissionStatus.SUBMITTED)
                .build();
        lateSubmission.setId(400L);

        GradeSubmissionRequest gradeRequest = new GradeSubmissionRequest(90.0, "Strong implementation, late penalty applied.");

        when(submissionRepository.findById(400L)).thenReturn(Optional.of(lateSubmission));
        when(userRepository.findByEmail("turing@educore.edu")).thenReturn(Optional.of(teacher));
        when(submissionRepository.save(any(Submission.class))).thenAnswer(inv -> inv.getArgument(0));

        SubmissionResponse response = submissionService.gradeSubmission(400L, gradeRequest, "turing@educore.edu");

        assertThat(response.marksObtained()).isEqualTo(90.0);
        assertThat(response.finalMarks()).isEqualTo(81.0);
        assertThat(response.letterGrade()).isEqualTo("A+");
        assertThat(response.status()).isEqualTo(SubmissionStatus.GRADED);
        assertThat(response.feedback()).isEqualTo("Strong implementation, late penalty applied.");
        assertThat(response.gradedByName()).isEqualTo("Prof. Alan Turing");
        verify(notificationService).notifyUsers(
                eq(List.of(student)),
                any(),
                eq(Set.of(ChannelType.IN_APP, ChannelType.EMAIL))
        );
    }
}
