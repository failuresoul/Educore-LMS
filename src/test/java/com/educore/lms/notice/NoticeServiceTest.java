package com.educore.lms.notice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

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
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class NoticeServiceTest {

    @Mock
    private NoticeRepository noticeRepository;

    @Mock
    private CourseRepository courseRepository;

    @Mock
    private EnrollmentRepository enrollmentRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private NotificationService notificationService;

    private NoticeMapper noticeMapper;
    private NoticeService noticeService;

    private User admin;
    private User ownerTeacher;
    private User otherTeacher;
    private User student;
    private Course course;

    @BeforeEach
    void setUp() {
        noticeMapper = new NoticeMapper();
        noticeService = new NoticeService(
                noticeRepository,
                courseRepository,
                enrollmentRepository,
                userRepository,
                notificationService,
                noticeMapper
        );

        Role adminRole = Role.builder().name(RoleName.ADMIN).build();
        adminRole.setId(1L);
        Role teacherRole = Role.builder().name(RoleName.TEACHER).build();
        teacherRole.setId(2L);
        Role studentRole = Role.builder().name(RoleName.STUDENT).build();
        studentRole.setId(3L);

        admin = User.builder()
                .fullName("System Admin")
                .email("admin@educore.edu")
                .password("encoded")
                .roles(Set.of(adminRole))
                .build();
        admin.setId(1L);

        ownerTeacher = User.builder()
                .fullName("Prof. Alan Turing")
                .email("turing@educore.edu")
                .password("encoded")
                .roles(Set.of(teacherRole))
                .build();
        ownerTeacher.setId(10L);

        otherTeacher = User.builder()
                .fullName("Prof. Grace Hopper")
                .email("hopper@educore.edu")
                .password("encoded")
                .roles(Set.of(teacherRole))
                .build();
        otherTeacher.setId(20L);

        student = User.builder()
                .fullName("Alice Student")
                .email("alice@educore.edu")
                .password("encoded")
                .roles(Set.of(studentRole))
                .build();
        student.setId(30L);

        course = Course.builder()
                .code("CSE3100")
                .title("Algorithms")
                .credit(3.0)
                .published(true)
                .teacher(ownerTeacher)
                .build();
        course.setId(100L);
    }

    @Test
    void createCourseNotice_byOwnerTeacher_savesAndSendsInAppNotification() {
        NoticeRequest request = new NoticeRequest(
                "Lab Rescheduled",
                "Tomorrow's lab moves to 2 PM.",
                NoticePriority.NORMAL,
                false,
                null
        );
        Enrollment enrollment = Enrollment.builder()
                .student(student)
                .course(course)
                .status(EnrollmentStatus.ACTIVE)
                .build();

        when(courseRepository.findById(100L)).thenReturn(Optional.of(course));
        when(userRepository.findByEmail("turing@educore.edu")).thenReturn(Optional.of(ownerTeacher));
        when(noticeRepository.save(any(Notice.class))).thenAnswer(inv -> {
            Notice saved = inv.getArgument(0);
            saved.setId(501L);
            return saved;
        });
        when(enrollmentRepository.findByCourseIdAndStatus(100L, EnrollmentStatus.ACTIVE))
                .thenReturn(List.of(enrollment));

        NoticeResponse response = noticeService.createCourseNotice(100L, request, "turing@educore.edu");

        assertThat(response.id()).isEqualTo(501L);
        assertThat(response.courseId()).isEqualTo(100L);
        assertThat(response.title()).isEqualTo("Lab Rescheduled");
        assertThat(response.priority()).isEqualTo(NoticePriority.NORMAL);
        verify(noticeRepository).save(any(Notice.class));
        verify(notificationService).notifyUsers(
                eq(List.of(student)),
                any(),
                eq(Set.of(ChannelType.IN_APP))
        );
    }

    @Test
    void createCourseNotice_byOtherTeacher_throwsForbiddenOperationException() {
        NoticeRequest request = new NoticeRequest(
                "Unauthorized Notice",
                "Should not be allowed.",
                NoticePriority.IMPORTANT,
                false,
                null
        );

        when(courseRepository.findById(100L)).thenReturn(Optional.of(course));
        when(userRepository.findByEmail("hopper@educore.edu")).thenReturn(Optional.of(otherTeacher));

        assertThatThrownBy(() -> noticeService.createCourseNotice(100L, request, "hopper@educore.edu"))
                .isInstanceOf(ForbiddenOperationException.class)
                .hasMessageContaining("not authorized");

        verify(noticeRepository, never()).save(any(Notice.class));
        verify(notificationService, never()).notifyUsers(any(), any(), any());
    }

    @Test
    void createGlobalNotice_byTeacher_throwsForbiddenOperationException() {
        NoticeRequest request = new NoticeRequest(
                "Campus Holiday",
                "University closed tomorrow.",
                NoticePriority.IMPORTANT,
                true,
                null
        );

        when(userRepository.findByEmail("turing@educore.edu")).thenReturn(Optional.of(ownerTeacher));

        assertThatThrownBy(() -> noticeService.createGlobalNotice(request, "turing@educore.edu"))
                .isInstanceOf(ForbiddenOperationException.class)
                .hasMessageContaining("Only administrators");

        verify(noticeRepository, never()).save(any(Notice.class));
        verify(notificationService, never()).notifyUsers(any(), any(), any());
    }

    @Test
    void getMyNotices_ordersPinnedFirstThenNewestAndHidesExpired() {
        Instant now = Instant.now();

        Notice olderUnpinned = Notice.builder()
                .title("Older Unpinned")
                .content("Body")
                .course(course)
                .author(ownerTeacher)
                .pinned(false)
                .priority(NoticePriority.NORMAL)
                .publishedAt(now.minus(2, ChronoUnit.HOURS))
                .build();
        olderUnpinned.setId(1L);

        Notice newerUnpinned = Notice.builder()
                .title("Newer Unpinned")
                .content("Body")
                .course(null)
                .author(admin)
                .pinned(false)
                .priority(NoticePriority.IMPORTANT)
                .publishedAt(now.minus(1, ChronoUnit.HOURS))
                .build();
        newerUnpinned.setId(2L);

        Notice pinnedOlder = Notice.builder()
                .title("Pinned Notice")
                .content("Body")
                .course(course)
                .author(ownerTeacher)
                .pinned(true)
                .priority(NoticePriority.NORMAL)
                .publishedAt(now.minus(5, ChronoUnit.HOURS))
                .build();
        pinnedOlder.setId(3L);

        Notice expired = Notice.builder()
                .title("Expired Notice")
                .content("Body")
                .course(null)
                .author(admin)
                .pinned(true)
                .priority(NoticePriority.URGENT)
                .publishedAt(now.minus(3, ChronoUnit.HOURS))
                .expiresAt(now.minus(1, ChronoUnit.MINUTES))
                .build();
        expired.setId(4L);

        Enrollment enrollment = Enrollment.builder()
                .student(student)
                .course(course)
                .status(EnrollmentStatus.ACTIVE)
                .build();

        when(userRepository.findByEmail("alice@educore.edu")).thenReturn(Optional.of(student));
        when(enrollmentRepository.findByStudentIdAndStatus(30L, EnrollmentStatus.ACTIVE))
                .thenReturn(List.of(enrollment));
        when(noticeRepository.findActiveGlobalAndCourseNotices(eq(Set.of(100L)), any(Instant.class)))
                .thenReturn(List.of(olderUnpinned, newerUnpinned, pinnedOlder, expired));

        List<NoticeResponse> result = noticeService.getMyNotices("alice@educore.edu");

        assertThat(result).extracting(NoticeResponse::title)
                .containsExactly("Pinned Notice", "Newer Unpinned", "Older Unpinned");
    }

    @Test
    void createCourseNotice_urgentPriority_notifiesWithBothInAppAndEmailChannels() {
        NoticeRequest urgentRequest = new NoticeRequest(
                "Exam Venue Changed",
                "Room moved to Auditorium A.",
                NoticePriority.URGENT,
                true,
                null
        );
        Enrollment enrollment = Enrollment.builder()
                .student(student)
                .course(course)
                .status(EnrollmentStatus.ACTIVE)
                .build();

        when(courseRepository.findById(100L)).thenReturn(Optional.of(course));
        when(userRepository.findByEmail("turing@educore.edu")).thenReturn(Optional.of(ownerTeacher));
        when(noticeRepository.save(any(Notice.class))).thenAnswer(inv -> {
            Notice saved = inv.getArgument(0);
            saved.setId(502L);
            return saved;
        });
        when(enrollmentRepository.findByCourseIdAndStatus(100L, EnrollmentStatus.ACTIVE))
                .thenReturn(List.of(enrollment));

        NoticeResponse response = noticeService.createCourseNotice(100L, urgentRequest, "turing@educore.edu");

        assertThat(response.priority()).isEqualTo(NoticePriority.URGENT);
        verify(notificationService).notifyUsers(
                eq(List.of(student)),
                any(),
                eq(Set.of(ChannelType.IN_APP, ChannelType.EMAIL))
        );
    }

    @Test
    void createGlobalNotice_urgentByAdmin_notifiesAllUsersWithBothChannels() {
        NoticeRequest request = new NoticeRequest(
                "System Maintenance",
                "Scheduled maintenance at midnight.",
                NoticePriority.URGENT,
                true,
                null
        );

        when(userRepository.findByEmail("admin@educore.edu")).thenReturn(Optional.of(admin));
        when(noticeRepository.save(any(Notice.class))).thenAnswer(inv -> {
            Notice saved = inv.getArgument(0);
            saved.setId(600L);
            return saved;
        });
        when(userRepository.findAll()).thenReturn(List.of(admin, ownerTeacher, student));

        NoticeResponse response = noticeService.createGlobalNotice(request, "admin@educore.edu");

        assertThat(response.courseId()).isNull();
        verify(notificationService).notifyUsers(
                eq(List.of(admin, ownerTeacher, student)),
                any(),
                eq(Set.of(ChannelType.IN_APP, ChannelType.EMAIL))
        );
    }

    @Test
    void getArchivedNotices_byTeacher_returnsOnlyOwnCourseExpiredNewestFirst() {
        Instant now = Instant.now();

        Notice olderExpired = Notice.builder()
                .title("Older Expired Course Notice")
                .content("Body")
                .course(course)
                .author(ownerTeacher)
                .pinned(true)
                .priority(NoticePriority.NORMAL)
                .publishedAt(now.minus(5, ChronoUnit.DAYS))
                .expiresAt(now.minus(2, ChronoUnit.DAYS))
                .build();
        olderExpired.setId(701L);

        Notice newerExpired = Notice.builder()
                .title("Newer Expired Course Notice")
                .content("Body")
                .course(course)
                .author(ownerTeacher)
                .pinned(false)
                .priority(NoticePriority.IMPORTANT)
                .publishedAt(now.minus(2, ChronoUnit.DAYS))
                .expiresAt(now.minus(1, ChronoUnit.HOURS))
                .build();
        newerExpired.setId(702L);

        Notice activeNotice = Notice.builder()
                .title("Still Active")
                .content("Body")
                .course(course)
                .author(ownerTeacher)
                .publishedAt(now.minus(1, ChronoUnit.HOURS))
                .expiresAt(now.plus(1, ChronoUnit.DAYS))
                .build();
        activeNotice.setId(703L);

        when(userRepository.findByEmail("turing@educore.edu")).thenReturn(Optional.of(ownerTeacher));
        when(courseRepository.findByTeacherIdOrderByCreatedAtDesc(10L)).thenReturn(List.of(course));
        when(noticeRepository.findExpiredByCourseIds(eq(Set.of(100L)), any(Instant.class)))
                .thenReturn(List.of(olderExpired, newerExpired, activeNotice));

        List<NoticeResponse> result = noticeService.getArchivedNotices("turing@educore.edu");

        assertThat(result).extracting(NoticeResponse::title)
                .containsExactly("Newer Expired Course Notice", "Older Expired Course Notice");
        verify(noticeRepository, never()).findAllExpiredNotices(any());
    }

    @Test
    void getArchivedNotices_byStudent_throwsForbiddenOperationException() {
        when(userRepository.findByEmail("alice@educore.edu")).thenReturn(Optional.of(student));

        assertThatThrownBy(() -> noticeService.getArchivedNotices("alice@educore.edu"))
                .isInstanceOf(ForbiddenOperationException.class)
                .hasMessageContaining("Only teachers and administrators");

        verify(noticeRepository, never()).findAllExpiredNotices(any());
        verify(noticeRepository, never()).findExpiredByCourseIds(any(), any());
    }

    @Test
    void getArchivedNotices_byAdmin_returnsAllExpiredNoticesNewestFirst() {
        Instant now = Instant.now();

        Notice expiredGlobal = Notice.builder()
                .title("Expired Global")
                .content("Body")
                .course(null)
                .author(admin)
                .publishedAt(now.minus(1, ChronoUnit.DAYS))
                .expiresAt(now.minus(1, ChronoUnit.HOURS))
                .build();
        expiredGlobal.setId(801L);

        Notice expiredCourse = Notice.builder()
                .title("Expired Course")
                .content("Body")
                .course(course)
                .author(ownerTeacher)
                .publishedAt(now.minus(3, ChronoUnit.DAYS))
                .expiresAt(now.minus(2, ChronoUnit.DAYS))
                .build();
        expiredCourse.setId(802L);

        when(userRepository.findByEmail("admin@educore.edu")).thenReturn(Optional.of(admin));
        when(noticeRepository.findAllExpiredNotices(any(Instant.class)))
                .thenReturn(List.of(expiredCourse, expiredGlobal));

        List<NoticeResponse> result = noticeService.getArchivedNotices("admin@educore.edu");

        assertThat(result).extracting(NoticeResponse::title)
                .containsExactly("Expired Global", "Expired Course");
    }
}
