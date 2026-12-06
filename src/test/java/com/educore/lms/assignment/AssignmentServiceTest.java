package com.educore.lms.assignment;

import com.educore.lms.common.exception.BadRequestException;
import com.educore.lms.common.exception.ForbiddenOperationException;
import com.educore.lms.common.exception.ResourceNotFoundException;
import com.educore.lms.course.Course;
import com.educore.lms.course.CourseRepository;
import com.educore.lms.enrollment.Enrollment;
import com.educore.lms.enrollment.EnrollmentRepository;
import com.educore.lms.enrollment.EnrollmentService;
import com.educore.lms.enrollment.EnrollmentStatus;
import com.educore.lms.notification.NotificationService;
import com.educore.lms.storage.StorageService;
import com.educore.lms.storage.StoredFile;
import com.educore.lms.user.Role;
import com.educore.lms.user.RoleName;
import com.educore.lms.user.User;
import com.educore.lms.user.UserRepository;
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
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.mock.web.MockMultipartFile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AssignmentServiceTest {

    @Mock
    private AssignmentRepository assignmentRepository;

    @Mock
    private CourseRepository courseRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private EnrollmentRepository enrollmentRepository;

    @Mock
    private EnrollmentService enrollmentService;

    @Mock
    private StorageService storageService;

    @Mock
    private NotificationService notificationService;

    private AssignmentService assignmentService;

    private User ownerTeacher;
    private User otherTeacher;
    private User student;
    private Course course;

    @BeforeEach
    void setUp() {
        assignmentService = new AssignmentService(
                assignmentRepository,
                courseRepository,
                userRepository,
                enrollmentRepository,
                enrollmentService,
                storageService,
                notificationService,
                new AssignmentMapper()
        );

        ownerTeacher = userWithRole(1L, "owner@educore.local", RoleName.TEACHER);
        otherTeacher = userWithRole(2L, "other@educore.local", RoleName.TEACHER);
        student = userWithRole(3L, "student@educore.local", RoleName.STUDENT);

        course = Course.builder()
                .code("CS301")
                .title("Software Engineering")
                .teacher(ownerTeacher)
                .build();
        course.setId(10L);
    }

    @Test
    void create_byOwnerTeacher_savesAndReturnsAssignment() {
        Instant dueAt = Instant.now().plus(7, ChronoUnit.DAYS);
        AssignmentRequest request = new AssignmentRequest(
                "Lab 1", "Implement Adapter pattern", dueAt, 100.0, true, 10.0);

        when(courseRepository.findById(course.getId())).thenReturn(Optional.of(course));
        when(userRepository.findByEmail(ownerTeacher.getEmail())).thenReturn(Optional.of(ownerTeacher));
        when(assignmentRepository.save(any(Assignment.class))).thenAnswer(inv -> {
            Assignment saved = inv.getArgument(0);
            saved.setId(50L);
            return saved;
        });

        AssignmentResponse response = assignmentService.create(
                course.getId(), request, null, ownerTeacher.getEmail());

        assertThat(response.id()).isEqualTo(50L);
        assertThat(response.title()).isEqualTo("Lab 1");
        assertThat(response.maxMarks()).isEqualTo(100.0);
        assertThat(response.allowLateSubmission()).isTrue();
        assertThat(response.latePenaltyPercent()).isEqualTo(10.0);
        assertThat(response.published()).isFalse();
        verify(assignmentRepository).save(any(Assignment.class));
    }

    @Test
    void create_byOtherTeacher_throwsForbiddenOperationException() {
        AssignmentRequest request = new AssignmentRequest(
                "Lab 1", "Details", Instant.now().plus(5, ChronoUnit.DAYS), 50.0, false, 0.0);

        when(courseRepository.findById(course.getId())).thenReturn(Optional.of(course));
        when(userRepository.findByEmail(otherTeacher.getEmail())).thenReturn(Optional.of(otherTeacher));

        assertThatThrownBy(() -> assignmentService.create(
                course.getId(), request, null, otherTeacher.getEmail()))
                .isInstanceOf(ForbiddenOperationException.class);
    }

    @Test
    void create_pastDueAt_throwsBadRequestException() {
        AssignmentRequest request = new AssignmentRequest(
                "Lab 1", "Details", Instant.now().minus(1, ChronoUnit.HOURS), 50.0, false, 0.0);

        when(courseRepository.findById(course.getId())).thenReturn(Optional.of(course));
        when(userRepository.findByEmail(ownerTeacher.getEmail())).thenReturn(Optional.of(ownerTeacher));

        assertThatThrownBy(() -> assignmentService.create(
                course.getId(), request, null, ownerTeacher.getEmail()))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void getById_unpublishedAssignmentAsStudent_throwsForbiddenOperationException() {
        Assignment assignment = Assignment.builder()
                .title("Draft Assignment")
                .course(course)
                .dueAt(Instant.now().plus(3, ChronoUnit.DAYS))
                .maxMarks(25.0)
                .published(false)
                .build();
        assignment.setId(60L);

        when(assignmentRepository.findById(60L)).thenReturn(Optional.of(assignment));
        when(userRepository.findByEmail(student.getEmail())).thenReturn(Optional.of(student));
        when(enrollmentService.isEnrolled(student.getId(), course.getId())).thenReturn(true);

        assertThatThrownBy(() -> assignmentService.getById(60L, student.getEmail()))
                .isInstanceOf(ForbiddenOperationException.class);
    }

    @Test
    void getUpcoming_enrolledStudent_returnsSortedAssignments() {
        Enrollment enrollment = Enrollment.builder()
                .student(student)
                .course(course)
                .status(EnrollmentStatus.ACTIVE)
                .enrolledAt(Instant.now().minus(10, ChronoUnit.DAYS))
                .build();

        Assignment sooner = Assignment.builder()
                .title("Assignment A")
                .course(course)
                .dueAt(Instant.now().plus(2, ChronoUnit.DAYS))
                .maxMarks(20.0)
                .published(true)
                .build();
        sooner.setId(71L);

        Assignment later = Assignment.builder()
                .title("Assignment B")
                .course(course)
                .dueAt(Instant.now().plus(10, ChronoUnit.DAYS))
                .maxMarks(30.0)
                .published(true)
                .build();
        later.setId(72L);

        when(userRepository.findByEmail(student.getEmail())).thenReturn(Optional.of(student));
        when(enrollmentRepository.findByStudentIdAndStatus(student.getId(), EnrollmentStatus.ACTIVE))
                .thenReturn(List.of(enrollment));
        when(assignmentRepository.findByCourseIdInAndPublishedTrueAndDueAtBetweenOrderByDueAtAsc(
                eq(List.of(course.getId())), any(Instant.class), any(Instant.class)))
                .thenReturn(List.of(sooner, later));

        List<AssignmentResponse> upcoming = assignmentService.getUpcoming(student.getEmail());

        assertThat(upcoming).extracting(AssignmentResponse::title)
                .containsExactly("Assignment A", "Assignment B");
    }

    @Test
    void create_withAttachment_storesFileNameAndExposesDownloadUrl() {
        Instant dueAt = Instant.now().plus(7, ChronoUnit.DAYS);
        AssignmentRequest request = new AssignmentRequest(
                "Lab 2", "See attached brief", dueAt, 50.0, false, 0.0);
        MockMultipartFile file = new MockMultipartFile(
                "file", "lab-2-brief.pdf", "application/pdf", "PDF".getBytes(StandardCharsets.UTF_8));

        when(courseRepository.findById(course.getId())).thenReturn(Optional.of(course));
        when(userRepository.findByEmail(ownerTeacher.getEmail())).thenReturn(Optional.of(ownerTeacher));
        when(storageService.store(file, "assignments/course-" + course.getId())).thenReturn(new StoredFile(
                "assignments/course-10/uuid_lab-2-brief.pdf", "lab-2-brief.pdf", "application/pdf", 3L,
                "/uploads/assignments/course-10/uuid_lab-2-brief.pdf"));
        when(assignmentRepository.save(any(Assignment.class))).thenAnswer(inv -> {
            Assignment saved = inv.getArgument(0);
            saved.setId(60L);
            return saved;
        });

        AssignmentResponse response = assignmentService.create(
                course.getId(), request, file, ownerTeacher.getEmail());

        assertThat(response.attachmentUrl()).isEqualTo("/api/assignments/60/attachment");
        assertThat(response.attachmentFileName()).isEqualTo("lab-2-brief.pdf");
    }

    @Test
    void downloadAttachment_enrolledStudentOnPublishedAssignment_returnsFile() {
        Assignment assignment = assignmentWithAttachment(true);
        Resource resource = new ByteArrayResource("PDF".getBytes(StandardCharsets.UTF_8));

        when(assignmentRepository.findById(assignment.getId())).thenReturn(Optional.of(assignment));
        when(userRepository.findByEmail(student.getEmail())).thenReturn(Optional.of(student));
        when(enrollmentService.isEnrolled(student.getId(), course.getId())).thenReturn(true);
        when(storageService.load(assignment.getStorageKey())).thenReturn(resource);

        AssignmentAttachment attachment = assignmentService.downloadAttachment(
                assignment.getId(), student.getEmail());

        assertThat(attachment.resource()).isSameAs(resource);
        assertThat(attachment.filename()).isEqualTo("brief.pdf");
        assertThat(attachment.contentType()).isEqualTo("application/pdf");
    }

    @Test
    void downloadAttachment_studentOnDraftAssignment_throwsForbidden() {
        Assignment assignment = assignmentWithAttachment(false);

        when(assignmentRepository.findById(assignment.getId())).thenReturn(Optional.of(assignment));
        when(userRepository.findByEmail(student.getEmail())).thenReturn(Optional.of(student));
        when(enrollmentService.isEnrolled(student.getId(), course.getId())).thenReturn(true);

        assertThatThrownBy(() -> assignmentService.downloadAttachment(assignment.getId(), student.getEmail()))
                .isInstanceOf(ForbiddenOperationException.class);
    }

    @Test
    void downloadAttachment_studentNotEnrolled_throwsForbidden() {
        Assignment assignment = assignmentWithAttachment(true);

        when(assignmentRepository.findById(assignment.getId())).thenReturn(Optional.of(assignment));
        when(userRepository.findByEmail(student.getEmail())).thenReturn(Optional.of(student));
        when(enrollmentService.isEnrolled(student.getId(), course.getId())).thenReturn(false);

        assertThatThrownBy(() -> assignmentService.downloadAttachment(assignment.getId(), student.getEmail()))
                .isInstanceOf(ForbiddenOperationException.class);
    }

    @Test
    void toResponse_legacyAttachmentWithoutStoredName_derivesNameFromStorageKey() {
        Assignment assignment = assignmentWithAttachment(true);
        assignment.setAttachmentFileName(null);
        assignment.setStorageKey("assignments/course-10/123e4567-e89b-12d3-a456-426614174000_lab_sheet.pdf");

        AssignmentResponse response = new AssignmentMapper().toResponse(assignment);

        assertThat(response.attachmentFileName()).isEqualTo("lab_sheet.pdf");
        assertThat(response.attachmentUrl()).isEqualTo("/api/assignments/80/attachment");
    }

    @Test
    void deleteAttachment_byOwnerTeacher_deletesFromStorageAndClearsFields() {
        Assignment assignment = assignmentWithAttachment(true);
        when(assignmentRepository.findById(80L)).thenReturn(Optional.of(assignment));
        when(userRepository.findByEmail(ownerTeacher.getEmail())).thenReturn(Optional.of(ownerTeacher));

        assignmentService.deleteAttachment(80L, ownerTeacher.getEmail());

        verify(storageService).delete("assignments/course-10/uuid_brief.pdf");
        assertThat(assignment.getStorageKey()).isNull();
        assertThat(assignment.getAttachmentFileName()).isNull();
        assertThat(assignment.getAttachmentContentType()).isNull();
        verify(assignmentRepository).save(assignment);
    }

    @Test
    void deleteAttachment_byOtherTeacher_throwsForbiddenOperationException() {
        Assignment assignment = assignmentWithAttachment(true);
        when(assignmentRepository.findById(80L)).thenReturn(Optional.of(assignment));
        when(userRepository.findByEmail(otherTeacher.getEmail())).thenReturn(Optional.of(otherTeacher));

        assertThatThrownBy(() -> assignmentService.deleteAttachment(80L, otherTeacher.getEmail()))
                .isInstanceOf(ForbiddenOperationException.class);
    }

    @Test
    void deleteAttachment_noAttachment_throwsResourceNotFoundException() {
        Assignment assignment = Assignment.builder()
                .title("No File")
                .course(course)
                .dueAt(Instant.now().plus(3, ChronoUnit.DAYS))
                .maxMarks(20.0)
                .published(true)
                .build();
        assignment.setId(81L);

        when(assignmentRepository.findById(81L)).thenReturn(Optional.of(assignment));
        when(userRepository.findByEmail(ownerTeacher.getEmail())).thenReturn(Optional.of(ownerTeacher));

        assertThatThrownBy(() -> assignmentService.deleteAttachment(81L, ownerTeacher.getEmail()))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    private Assignment assignmentWithAttachment(boolean published) {
        Assignment assignment = Assignment.builder()
                .title("Lab 3")
                .course(course)
                .dueAt(Instant.now().plus(3, ChronoUnit.DAYS))
                .maxMarks(20.0)
                .published(published)
                .storageKey("assignments/course-10/uuid_brief.pdf")
                .attachmentFileName("brief.pdf")
                .attachmentContentType("application/pdf")
                .build();
        assignment.setId(80L);
        return assignment;
    }

    private User userWithRole(Long id, String email, RoleName roleName) {
        User user = User.builder()
                .fullName(roleName.name() + " User")
                .email(email)
                .password("encoded")
                .roles(Set.of(Role.builder().name(roleName).build()))
                .build();
        user.setId(id);
        return user;
    }
}
