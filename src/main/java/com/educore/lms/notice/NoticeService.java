package com.educore.lms.notice;

import com.educore.lms.common.exception.BadRequestException;
import com.educore.lms.common.exception.ForbiddenOperationException;
import com.educore.lms.common.exception.ResourceNotFoundException;
import com.educore.lms.course.Course;
import com.educore.lms.course.CourseRepository;
import com.educore.lms.enrollment.Enrollment;
import com.educore.lms.enrollment.EnrollmentRepository;
import com.educore.lms.enrollment.EnrollmentStatus;
import com.educore.lms.notification.ChannelType;
import com.educore.lms.notification.NoticeNotification;
import com.educore.lms.notification.NotificationService;
import com.educore.lms.user.RoleName;
import com.educore.lms.user.User;
import com.educore.lms.user.UserRepository;
import java.time.Instant;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Design Pattern: Singleton - Spring-managed singleton service for global and course notices.
 */
@Service
@RequiredArgsConstructor
public class NoticeService {

    private static final Comparator<Notice> NOTICE_ORDER_COMPARATOR = Comparator
            .comparing(Notice::isPinned).reversed()
            .thenComparing(Notice::getPublishedAt, Comparator.nullsLast(Comparator.reverseOrder()));

    private static final Comparator<Notice> NEWEST_FIRST_COMPARATOR = Comparator
            .comparing(Notice::getPublishedAt, Comparator.nullsLast(Comparator.reverseOrder()));

    private final NoticeRepository noticeRepository;
    private final CourseRepository courseRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final UserRepository userRepository;
    private final NotificationService notificationService;
    private final NoticeMapper noticeMapper;

    @Transactional(readOnly = true)
    public List<NoticeResponse> getMyNotices(String currentUserEmail) {
        User user = findUserByEmail(currentUserEmail);
        Instant now = Instant.now();

        List<Notice> notices;
        if (isAdmin(user)) {
            notices = noticeRepository.findAllActiveNotices(now);
        } else {
            Set<Long> myCourseIds = collectUserCourseIds(user);
            if (myCourseIds.isEmpty()) {
                notices = noticeRepository.findActiveGlobalNotices(now);
            } else {
                notices = noticeRepository.findActiveGlobalAndCourseNotices(myCourseIds, now);
            }
        }

        return notices.stream()
                .filter(notice -> isNotExpired(notice, now))
                .sorted(NOTICE_ORDER_COMPARATOR)
                .map(noticeMapper::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<NoticeResponse> getArchivedNotices(String currentUserEmail) {
        User user = findUserByEmail(currentUserEmail);
        Instant now = Instant.now();

        List<Notice> notices;
        if (isAdmin(user)) {
            notices = noticeRepository.findAllExpiredNotices(now);
        } else if (hasRole(user, RoleName.TEACHER)) {
            Set<Long> ownedCourseIds = new HashSet<>();
            courseRepository.findByTeacherIdOrderByCreatedAtDesc(user.getId())
                    .forEach(course -> ownedCourseIds.add(course.getId()));
            if (ownedCourseIds.isEmpty()) {
                return List.of();
            }
            notices = noticeRepository.findExpiredByCourseIds(ownedCourseIds, now);
        } else {
            throw new ForbiddenOperationException("Only teachers and administrators can view archived notices");
        }

        return notices.stream()
                .filter(notice -> isExpired(notice, now))
                .sorted(NEWEST_FIRST_COMPARATOR)
                .map(noticeMapper::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<NoticeResponse> getCourseNotices(Long courseId, String currentUserEmail) {
        Course course = findCourseById(courseId);
        User user = findUserByEmail(currentUserEmail);
        verifyCourseReadAccess(course, user);

        Instant now = Instant.now();
        return noticeRepository.findActiveByCourseId(courseId, now).stream()
                .filter(notice -> isNotExpired(notice, now))
                .sorted(NOTICE_ORDER_COMPARATOR)
                .map(noticeMapper::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public NoticeResponse getNoticeById(Long id, String currentUserEmail) {
        Notice notice = findNoticeById(id);
        User user = findUserByEmail(currentUserEmail);

        if (notice.getCourse() != null) {
            verifyCourseReadAccess(notice.getCourse(), user);
        }

        return noticeMapper.toResponse(notice);
    }

    @Transactional
    public NoticeResponse createGlobalNotice(NoticeRequest request, String currentUserEmail) {
        User author = findUserByEmail(currentUserEmail);
        if (!isAdmin(author)) {
            throw new ForbiddenOperationException("Only administrators can create global notices");
        }

        validateRequest(request);

        Notice notice = noticeMapper.toEntity(request, null, author);
        Notice saved = noticeRepository.save(notice);

        List<User> allUsers = userRepository.findAll();
        dispatchNotifications(saved, allUsers);

        return noticeMapper.toResponse(saved);
    }

    @Transactional
    public NoticeResponse createCourseNotice(Long courseId, NoticeRequest request, String currentUserEmail) {
        Course course = findCourseById(courseId);
        User author = findUserByEmail(currentUserEmail);
        if (!isAdmin(author) && !isTeacherOwner(course, author)) {
            throw new ForbiddenOperationException("You are not authorized to post notices in this course");
        }

        validateRequest(request);

        Notice notice = noticeMapper.toEntity(request, course, author);
        Notice saved = noticeRepository.save(notice);

        List<User> enrolledStudents = enrollmentRepository
                .findByCourseIdAndStatus(courseId, EnrollmentStatus.ACTIVE)
                .stream()
                .map(Enrollment::getStudent)
                .toList();
        dispatchNotifications(saved, enrolledStudents);

        return noticeMapper.toResponse(saved);
    }

    @Transactional
    public NoticeResponse updateNotice(Long id, NoticeRequest request, String currentUserEmail) {
        Notice notice = findNoticeById(id);
        User currentUser = findUserByEmail(currentUserEmail);
        verifyAuthorOrAdmin(notice, currentUser, "update");

        validateRequest(request);

        noticeMapper.updateEntity(notice, request);
        Notice saved = noticeRepository.save(notice);
        return noticeMapper.toResponse(saved);
    }

    @Transactional
    public void deleteNotice(Long id, String currentUserEmail) {
        Notice notice = findNoticeById(id);
        User currentUser = findUserByEmail(currentUserEmail);
        verifyAuthorOrAdmin(notice, currentUser, "delete");

        noticeRepository.delete(notice);
    }

    @Transactional
    public NoticeResponse togglePin(Long id, Boolean pinned, String currentUserEmail) {
        Notice notice = findNoticeById(id);
        User currentUser = findUserByEmail(currentUserEmail);
        if (!isAdmin(currentUser)
                && !isAuthor(notice, currentUser)
                && !isTeacherOwner(notice.getCourse(), currentUser)) {
            throw new ForbiddenOperationException("You are not authorized to pin this notice");
        }

        boolean targetPinned = pinned != null ? pinned : !notice.isPinned();
        notice.setPinned(targetPinned);
        Notice saved = noticeRepository.save(notice);
        return noticeMapper.toResponse(saved);
    }

    private void dispatchNotifications(Notice notice, List<User> recipients) {
        if (recipients == null || recipients.isEmpty()) {
            return;
        }
        Set<ChannelType> channels = notice.getPriority() == NoticePriority.URGENT
                ? Set.of(ChannelType.IN_APP, ChannelType.EMAIL)
                : Set.of(ChannelType.IN_APP);

        notificationService.notifyUsers(
                recipients,
                channel -> new NoticeNotification(channel, notice.getTitle(), notice.getCourse()),
                channels
        );
    }

    private Set<Long> collectUserCourseIds(User user) {
        Set<Long> courseIds = new HashSet<>();
        if (hasRole(user, RoleName.TEACHER)) {
            courseRepository.findByTeacherIdOrderByCreatedAtDesc(user.getId())
                    .forEach(course -> courseIds.add(course.getId()));
        }
        if (hasRole(user, RoleName.STUDENT)) {
            enrollmentRepository.findByStudentIdAndStatus(user.getId(), EnrollmentStatus.ACTIVE)
                    .forEach(enrollment -> {
                        if (enrollment.getCourse() != null) {
                            courseIds.add(enrollment.getCourse().getId());
                        }
                    });
        }
        return courseIds;
    }

    private boolean isNotExpired(Notice notice, Instant now) {
        return notice.getExpiresAt() == null || notice.getExpiresAt().isAfter(now);
    }

    private boolean isExpired(Notice notice, Instant now) {
        return notice.getExpiresAt() != null && !notice.getExpiresAt().isAfter(now);
    }

    private void validateRequest(NoticeRequest request) {
        if (request == null || request.title() == null || request.title().isBlank()) {
            throw new BadRequestException("Notice title is required");
        }
        if (request.content() == null || request.content().isBlank()) {
            throw new BadRequestException("Notice content is required");
        }
    }

    private void verifyCourseReadAccess(Course course, User user) {
        if (isAdmin(user) || isTeacherOwner(course, user)) {
            return;
        }
        boolean enrolled = enrollmentRepository.existsByStudentIdAndCourseIdAndStatus(
                user.getId(), course.getId(), EnrollmentStatus.ACTIVE);
        if (!enrolled) {
            throw new ForbiddenOperationException("You are not authorized to view notices of this course");
        }
    }

    private void verifyAuthorOrAdmin(Notice notice, User currentUser, String action) {
        if (!isAdmin(currentUser) && !isAuthor(notice, currentUser)) {
            throw new ForbiddenOperationException("You are not authorized to " + action + " this notice");
        }
    }

    private boolean isAuthor(Notice notice, User user) {
        return notice.getAuthor() != null
                && user != null
                && notice.getAuthor().getId() != null
                && notice.getAuthor().getId().equals(user.getId());
    }

    private boolean isTeacherOwner(Course course, User user) {
        return course != null
                && course.getTeacher() != null
                && user != null
                && course.getTeacher().getId() != null
                && course.getTeacher().getId().equals(user.getId());
    }

    private boolean isAdmin(User user) {
        return hasRole(user, RoleName.ADMIN);
    }

    private boolean hasRole(User user, RoleName roleName) {
        return user != null
                && user.getRoles() != null
                && user.getRoles().stream().anyMatch(role -> role.getName() == roleName);
    }

    private Notice findNoticeById(Long id) {
        return noticeRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Notice not found with id: " + id));
    }

    private Course findCourseById(Long courseId) {
        return courseRepository.findById(courseId)
                .orElseThrow(() -> new ResourceNotFoundException("Course not found with id: " + courseId));
    }

    private User findUserByEmail(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with email: " + email));
    }
}
