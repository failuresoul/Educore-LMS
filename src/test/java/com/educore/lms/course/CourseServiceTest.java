package com.educore.lms.course;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.educore.lms.common.exception.ConflictException;
import com.educore.lms.common.exception.ForbiddenOperationException;
import com.educore.lms.common.exception.ResourceNotFoundException;
import com.educore.lms.enrollment.EnrollmentRepository;
import com.educore.lms.enrollment.EnrollmentStatus;
import com.educore.lms.user.Role;
import com.educore.lms.user.RoleName;
import com.educore.lms.user.User;
import com.educore.lms.user.UserRepository;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CourseServiceTest {

    @Mock
    private CourseRepository courseRepository;

    @Mock
    private CourseModuleRepository courseModuleRepository;

    @Mock
    private EnrollmentRepository enrollmentRepository;

    @Mock
    private UserRepository userRepository;

    private CourseMapper courseMapper;

    @Mock
    private CourseContentCleaner courseContentCleaner;
    private CourseService courseService;

    private User teacher;
    private User otherTeacher;
    private User admin;
    private Course sampleCourse;

    @BeforeEach
    void setUp() {
        courseMapper = new CourseMapper();
        courseService = new CourseService(
                courseRepository,
                courseModuleRepository,
                enrollmentRepository,
                userRepository,
                courseMapper,
                courseContentCleaner
        );

        Role teacherRole = Role.builder().name(RoleName.TEACHER).build();
        teacherRole.setId(2L);
        Role adminRole = Role.builder().name(RoleName.ADMIN).build();
        adminRole.setId(1L);

        teacher = User.builder()
                .fullName("Prof. John Smith")
                .email("teacher@educore.edu")
                .password("encoded_pass")
                .roles(Set.of(teacherRole))
                .build();
        teacher.setId(10L);

        otherTeacher = User.builder()
                .fullName("Prof. Alan Turing")
                .email("other.teacher@educore.edu")
                .password("encoded_pass")
                .roles(Set.of(teacherRole))
                .build();
        otherTeacher.setId(20L);

        admin = User.builder()
                .fullName("Admin User")
                .email("admin@educore.edu")
                .password("encoded_pass")
                .roles(Set.of(adminRole))
                .build();
        admin.setId(1L);

        sampleCourse = Course.builder()
                .code("CSE3220")
                .title("Software Architecture")
                .description("In-depth study of software architecture and patterns")
                .credit(3.0)
                .published(true)
                .teacher(teacher)
                .build();
        sampleCourse.setId(100L);
    }

    @Test
    void createCourse_validRequest_createsAndReturnsCourse() {
        CourseRequest request = new CourseRequest(
                "CSE3220",
                "Software Architecture",
                "In-depth study of software architecture and patterns",
                3.0,
                true
        );

        when(userRepository.findByEmail("teacher@educore.edu")).thenReturn(Optional.of(teacher));
        when(courseRepository.existsByCodeIgnoreCase("CSE3220")).thenReturn(false);
        when(courseRepository.save(any(Course.class))).thenAnswer(invocation -> {
            Course saved = invocation.getArgument(0);
            saved.setId(100L);
            return saved;
        });

        CourseResponse response = courseService.createCourse(request, "teacher@educore.edu");

        assertThat(response).isNotNull();
        assertThat(response.id()).isEqualTo(100L);
        assertThat(response.code()).isEqualTo("CSE3220");
        assertThat(response.title()).isEqualTo("Software Architecture");
        assertThat(response.credit()).isEqualTo(3.0);
        assertThat(response.teacherId()).isEqualTo(10L);
        assertThat(response.teacherName()).isEqualTo("Prof. John Smith");
        assertThat(response.moduleCount()).isZero();
        assertThat(response.enrolledCount()).isZero();
        verify(courseRepository).save(any(Course.class));
    }

    @Test
    void createCourse_duplicateCode_throwsConflictException() {
        CourseRequest request = new CourseRequest(
                "CSE3220",
                "Software Architecture",
                "Description",
                3.0,
                false
        );

        when(userRepository.findByEmail("teacher@educore.edu")).thenReturn(Optional.of(teacher));
        when(courseRepository.existsByCodeIgnoreCase("CSE3220")).thenReturn(true);

        assertThatThrownBy(() -> courseService.createCourse(request, "teacher@educore.edu"))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("already exists");

        verify(courseRepository, never()).save(any(Course.class));
    }

    @Test
    void updateCourse_byNonOwnerTeacher_throwsForbiddenOperationException() {
        CourseRequest updateRequest = new CourseRequest(
                "CSE3220",
                "Updated Architecture",
                "Updated Description",
                4.0,
                true
        );

        when(courseRepository.findById(100L)).thenReturn(Optional.of(sampleCourse));
        when(userRepository.findByEmail("other.teacher@educore.edu")).thenReturn(Optional.of(otherTeacher));

        assertThatThrownBy(() -> courseService.updateCourse(100L, updateRequest, "other.teacher@educore.edu"))
                .isInstanceOf(ForbiddenOperationException.class)
                .hasMessageContaining("not authorized to update");

        verify(courseRepository, never()).save(any(Course.class));
    }

    @Test
    void updateCourse_byOwner_updatesAndReturnsCourse() {
        CourseRequest updateRequest = new CourseRequest(
                "CSE3220",
                "Updated Title",
                "New description",
                4.0,
                true
        );

        when(courseRepository.findById(100L)).thenReturn(Optional.of(sampleCourse));
        when(userRepository.findByEmail("teacher@educore.edu")).thenReturn(Optional.of(teacher));
        when(courseRepository.existsByCodeIgnoreCaseAndIdNot("CSE3220", 100L)).thenReturn(false);
        when(courseRepository.save(any(Course.class))).thenReturn(sampleCourse);
        when(courseModuleRepository.countByCourseId(100L)).thenReturn(4);
        when(enrollmentRepository.countByCourseIdAndStatus(100L, EnrollmentStatus.ACTIVE)).thenReturn(25L);

        CourseResponse response = courseService.updateCourse(100L, updateRequest, "teacher@educore.edu");

        assertThat(response.title()).isEqualTo("Updated Title");
        assertThat(response.credit()).isEqualTo(4.0);
        assertThat(response.moduleCount()).isEqualTo(4);
        assertThat(response.enrolledCount()).isEqualTo(25L);
        verify(courseRepository).save(sampleCourse);
    }

    @Test
    void deleteCourse_notFound_throwsResourceNotFoundException() {
        when(courseRepository.findById(999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> courseService.deleteCourse(999L, "teacher@educore.edu"))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Course not found with id: 999");

        verify(courseContentCleaner, never()).deleteCourse(any(Course.class));
    }

    @Test
    void deleteCourse_byNonOwner_throwsForbiddenOperationException() {
        when(courseRepository.findById(100L)).thenReturn(Optional.of(sampleCourse));
        when(userRepository.findByEmail("other.teacher@educore.edu")).thenReturn(Optional.of(otherTeacher));

        assertThatThrownBy(() -> courseService.deleteCourse(100L, "other.teacher@educore.edu"))
                .isInstanceOf(ForbiddenOperationException.class)
                .hasMessageContaining("not authorized to delete");

        verify(courseContentCleaner, never()).deleteCourse(any(Course.class));
    }

    @Test
    void deleteCourse_byAdmin_deletesSuccessfully() {
        when(courseRepository.findById(100L)).thenReturn(Optional.of(sampleCourse));
        when(userRepository.findByEmail("admin@educore.edu")).thenReturn(Optional.of(admin));

        courseService.deleteCourse(100L, "admin@educore.edu");

        verify(courseContentCleaner).deleteCourse(sampleCourse);
    }

    @Test
    void getMyCourses_admin_returnsAllCoursesIncludingDrafts() {
        Course draft = Course.builder()
                .code("CSE4100")
                .title("Draft Course")
                .credit(3.0)
                .published(false)
                .teacher(otherTeacher)
                .build();
        draft.setId(200L);
        when(userRepository.findByEmail("admin@educore.edu")).thenReturn(Optional.of(admin));
        when(courseRepository.findAllByOrderByCreatedAtDesc()).thenReturn(List.of(draft, sampleCourse));

        List<CourseResponse> courses = courseService.getMyCourses("admin@educore.edu");

        assertThat(courses).extracting(CourseResponse::code).containsExactly("CSE4100", "CSE3220");
        verify(courseRepository, never()).findByTeacherIdOrderByCreatedAtDesc(any());
    }
}
