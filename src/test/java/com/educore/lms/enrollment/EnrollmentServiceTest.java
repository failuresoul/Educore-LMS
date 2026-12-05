package com.educore.lms.enrollment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.educore.lms.common.exception.BadRequestException;
import com.educore.lms.common.exception.ConflictException;
import com.educore.lms.common.exception.ForbiddenOperationException;
import com.educore.lms.common.exception.ResourceNotFoundException;
import com.educore.lms.course.Course;
import com.educore.lms.course.CourseRepository;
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
class EnrollmentServiceTest {

    @Mock
    private EnrollmentRepository enrollmentRepository;

    @Mock
    private CourseRepository courseRepository;

    @Mock
    private UserRepository userRepository;

    private EnrollmentMapper enrollmentMapper;
    private EnrollmentService enrollmentService;

    private User student;
    private User teacher;
    private User nonOwnerTeacher;
    private Course publishedCourse;
    private Course unpublishedCourse;

    @BeforeEach
    void setUp() {
        enrollmentMapper = new EnrollmentMapper();
        enrollmentService = new EnrollmentService(
                enrollmentRepository,
                courseRepository,
                userRepository,
                enrollmentMapper
        );

        Role studentRole = Role.builder().name(RoleName.STUDENT).build();
        studentRole.setId(3L);
        Role teacherRole = Role.builder().name(RoleName.TEACHER).build();
        teacherRole.setId(2L);

        student = User.builder()
                .fullName("Alice Student")
                .email("student@educore.edu")
                .password("encoded_pass")
                .roles(Set.of(studentRole))
                .build();
        student.setId(50L);

        teacher = User.builder()
                .fullName("Prof. John Smith")
                .email("teacher@educore.edu")
                .password("encoded_pass")
                .roles(Set.of(teacherRole))
                .build();
        teacher.setId(10L);

        nonOwnerTeacher = User.builder()
                .fullName("Prof. Alan Turing")
                .email("other@educore.edu")
                .password("encoded_pass")
                .roles(Set.of(teacherRole))
                .build();
        nonOwnerTeacher.setId(20L);

        publishedCourse = Course.builder()
                .code("CSE3220")
                .title("Software Architecture")
                .credit(3.0)
                .published(true)
                .teacher(teacher)
                .build();
        publishedCourse.setId(100L);

        unpublishedCourse = Course.builder()
                .code("CSE4100")
                .title("Advanced AI")
                .credit(3.0)
                .published(false)
                .teacher(teacher)
                .build();
        unpublishedCourse.setId(200L);
    }

    @Test
    void enrollStudent_publishedCourseNotEnrolled_enrollsSuccessfully() {
        when(userRepository.findByEmail("student@educore.edu")).thenReturn(Optional.of(student));
        when(courseRepository.findById(100L)).thenReturn(Optional.of(publishedCourse));
        when(enrollmentRepository.findByStudentIdAndCourseId(50L, 100L)).thenReturn(Optional.empty());
        when(enrollmentRepository.save(any(Enrollment.class))).thenAnswer(invocation -> {
            Enrollment saved = invocation.getArgument(0);
            saved.setId(1L);
            return saved;
        });

        EnrollmentResponse response = enrollmentService.enrollStudent(100L, "student@educore.edu");

        assertThat(response).isNotNull();
        assertThat(response.id()).isEqualTo(1L);
        assertThat(response.studentId()).isEqualTo(50L);
        assertThat(response.studentName()).isEqualTo("Alice Student");
        assertThat(response.courseId()).isEqualTo(100L);
        assertThat(response.courseCode()).isEqualTo("CSE3220");
        assertThat(response.status()).isEqualTo(EnrollmentStatus.ACTIVE);
        verify(enrollmentRepository).save(any(Enrollment.class));
    }

    @Test
    void enrollStudent_alreadyEnrolledActive_throwsConflictException() {
        Enrollment activeEnrollment = Enrollment.builder()
                .student(student)
                .course(publishedCourse)
                .enrolledAt(Instant.now().minusSeconds(3600))
                .status(EnrollmentStatus.ACTIVE)
                .build();
        activeEnrollment.setId(1L);

        when(userRepository.findByEmail("student@educore.edu")).thenReturn(Optional.of(student));
        when(courseRepository.findById(100L)).thenReturn(Optional.of(publishedCourse));
        when(enrollmentRepository.findByStudentIdAndCourseId(50L, 100L)).thenReturn(Optional.of(activeEnrollment));

        assertThatThrownBy(() -> enrollmentService.enrollStudent(100L, "student@educore.edu"))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("already enrolled");

        verify(enrollmentRepository, never()).save(any(Enrollment.class));
    }

    @Test
    void enrollStudent_unpublishedCourse_throwsBadRequestException() {
        when(userRepository.findByEmail("student@educore.edu")).thenReturn(Optional.of(student));
        when(courseRepository.findById(200L)).thenReturn(Optional.of(unpublishedCourse));

        assertThatThrownBy(() -> enrollmentService.enrollStudent(200L, "student@educore.edu"))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Cannot enroll in an unpublished course");

        verify(enrollmentRepository, never()).save(any(Enrollment.class));
    }

    @Test
    void dropCourse_activeEnrollment_setsStatusToDropped() {
        Enrollment activeEnrollment = Enrollment.builder()
                .student(student)
                .course(publishedCourse)
                .enrolledAt(Instant.now().minusSeconds(3600))
                .status(EnrollmentStatus.ACTIVE)
                .build();
        activeEnrollment.setId(1L);

        when(userRepository.findByEmail("student@educore.edu")).thenReturn(Optional.of(student));
        when(courseRepository.findById(100L)).thenReturn(Optional.of(publishedCourse));
        when(enrollmentRepository.findByStudentIdAndCourseId(50L, 100L)).thenReturn(Optional.of(activeEnrollment));

        enrollmentService.dropCourse(100L, "student@educore.edu");

        assertThat(activeEnrollment.getStatus()).isEqualTo(EnrollmentStatus.DROPPED);
        verify(enrollmentRepository).save(activeEnrollment);
    }

    @Test
    void dropCourse_notEnrolled_throwsResourceNotFoundException() {
        when(userRepository.findByEmail("student@educore.edu")).thenReturn(Optional.of(student));
        when(courseRepository.findById(100L)).thenReturn(Optional.of(publishedCourse));
        when(enrollmentRepository.findByStudentIdAndCourseId(50L, 100L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> enrollmentService.dropCourse(100L, "student@educore.edu"))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Enrollment not found");

        verify(enrollmentRepository, never()).save(any(Enrollment.class));
    }

    @Test
    void isEnrolled_activeStudent_returnsTrue() {
        when(enrollmentRepository.existsByStudentIdAndCourseIdAndStatus(50L, 100L, EnrollmentStatus.ACTIVE))
                .thenReturn(true);

        boolean enrolled = enrollmentService.isEnrolled(50L, 100L);

        assertThat(enrolled).isTrue();
    }

    @Test
    void isEnrolled_notEnrolledStudent_returnsFalse() {
        when(enrollmentRepository.existsByStudentIdAndCourseIdAndStatus(50L, 100L, EnrollmentStatus.ACTIVE))
                .thenReturn(false);

        boolean enrolled = enrollmentService.isEnrolled(50L, 100L);

        assertThat(enrolled).isFalse();
    }

    @Test
    void getCourseStudents_byOwnerTeacher_returnsStudents() {
        Enrollment enrollment = Enrollment.builder()
                .student(student)
                .course(publishedCourse)
                .enrolledAt(Instant.now())
                .status(EnrollmentStatus.ACTIVE)
                .build();
        enrollment.setId(1L);

        when(courseRepository.findById(100L)).thenReturn(Optional.of(publishedCourse));
        when(userRepository.findByEmail("teacher@educore.edu")).thenReturn(Optional.of(teacher));
        when(enrollmentRepository.findByCourseIdWithStudent(100L)).thenReturn(List.of(enrollment));

        List<EnrollmentResponse> responses = enrollmentService.getCourseStudents(100L, "teacher@educore.edu");

        assertThat(responses).hasSize(1);
        assertThat(responses.get(0).studentId()).isEqualTo(50L);
        assertThat(responses.get(0).studentEmail()).isEqualTo("student@educore.edu");
    }

    @Test
    void getCourseStudents_byNonOwnerTeacher_throwsForbiddenOperationException() {
        when(courseRepository.findById(100L)).thenReturn(Optional.of(publishedCourse));
        when(userRepository.findByEmail("other@educore.edu")).thenReturn(Optional.of(nonOwnerTeacher));

        assertThatThrownBy(() -> enrollmentService.getCourseStudents(100L, "other@educore.edu"))
                .isInstanceOf(ForbiddenOperationException.class)
                .hasMessageContaining("not authorized to view students");

        verify(enrollmentRepository, never()).findByCourseIdWithStudent(any());
    }
}
