package com.educore.lms.assignment;

import com.educore.lms.common.exception.BadRequestException;
import com.educore.lms.common.exception.ForbiddenOperationException;
import com.educore.lms.course.Course;
import com.educore.lms.course.CourseRepository;
import com.educore.lms.enrollment.Enrollment;
import com.educore.lms.enrollment.EnrollmentRepository;
import com.educore.lms.enrollment.EnrollmentService;
import com.educore.lms.enrollment.EnrollmentStatus;
import com.educore.lms.notification.NotificationService;
import com.educore.lms.storage.StorageService;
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
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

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
                new AssignmentMapper(storageService)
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
