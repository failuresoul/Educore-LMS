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
import com.educore.lms.notification.ChannelType;
import com.educore.lms.notification.DeadlineNotification;
import com.educore.lms.notification.NotificationService;
import com.educore.lms.storage.StorageService;
import com.educore.lms.storage.StoredFile;
import com.educore.lms.user.RoleName;
import com.educore.lms.user.User;
import com.educore.lms.user.UserRepository;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

/**
 * Design Pattern: Singleton - Spring-managed singleton service for assignment management.
 */
@Service
@RequiredArgsConstructor
public class AssignmentService {

    private final AssignmentRepository assignmentRepository;
    private final CourseRepository courseRepository;
    private final UserRepository userRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final EnrollmentService enrollmentService;
    private final StorageService storageService;
    private final NotificationService notificationService;
    private final AssignmentMapper assignmentMapper;

    @Transactional(readOnly = true)
    public List<AssignmentResponse> listByCourse(Long courseId, String currentUserEmail) {
        Course course = findCourseById(courseId);
        User currentUser = findUserByEmail(currentUserEmail);

        if (isAdminOrCourseOwner(course, currentUser)) {
            return assignmentRepository.findByCourseIdOrderByDueAtAsc(courseId).stream()
                    .map(assignmentMapper::toResponse)
                    .toList();
        }

        verifyEnrolled(currentUser.getId(), courseId);
        return assignmentRepository.findByCourseIdAndPublishedTrueOrderByDueAtAsc(courseId).stream()
                .map(assignmentMapper::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public AssignmentResponse getById(Long id, String currentUserEmail) {
        Assignment assignment = findAssignmentById(id);
        User currentUser = findUserByEmail(currentUserEmail);
        Course course = assignment.getCourse();

        if (isAdminOrCourseOwner(course, currentUser)) {
            return assignmentMapper.toResponse(assignment);
        }

        verifyEnrolled(currentUser.getId(), course.getId());
        if (!assignment.isPublished()) {
            throw new ForbiddenOperationException("Assignment is not published yet");
        }
        return assignmentMapper.toResponse(assignment);
    }

    @Transactional
    public AssignmentResponse create(
            Long courseId,
            AssignmentRequest request,
            MultipartFile attachment,
            String currentUserEmail
    ) {
        Course course = findCourseById(courseId);
        User currentUser = findUserByEmail(currentUserEmail);
        verifyCourseOwnerOrAdmin(course, currentUser, "create assignments in");

        validateRequest(request, true);

        Assignment assignment = assignmentMapper.toEntity(request, course);
        if (attachment != null && !attachment.isEmpty()) {
            applyAttachment(assignment, storageService.store(attachment, "assignments/course-" + courseId));
        }
        Assignment saved = assignmentRepository.save(assignment);
        return assignmentMapper.toResponse(saved);
    }

    @Transactional
    public AssignmentResponse update(
            Long id,
            AssignmentRequest request,
            MultipartFile attachment,
            String currentUserEmail
    ) {
        Assignment assignment = findAssignmentById(id);
        User currentUser = findUserByEmail(currentUserEmail);
        verifyCourseOwnerOrAdmin(assignment.getCourse(), currentUser, "update assignments in");

        validateRequest(request, false);
        assignmentMapper.updateEntity(assignment, request);

        if (attachment != null && !attachment.isEmpty()) {
            if (StringUtils.hasText(assignment.getStorageKey())) {
                storageService.delete(assignment.getStorageKey());
            }
            applyAttachment(assignment, storageService.store(
                    attachment, "assignments/course-" + assignment.getCourse().getId()));
        }

        Assignment saved = assignmentRepository.save(assignment);
        return assignmentMapper.toResponse(saved);
    }

    /**
     * Streams the teacher's attachment. Same access rules as viewing the assignment:
     * admin or course owner always, enrolled students only once it is published.
     */
    @Transactional(readOnly = true)
    public AssignmentAttachment downloadAttachment(Long id, String currentUserEmail) {
        Assignment assignment = findAssignmentById(id);
        User currentUser = findUserByEmail(currentUserEmail);
        Course course = assignment.getCourse();

        if (!isAdminOrCourseOwner(course, currentUser)) {
            verifyEnrolled(currentUser.getId(), course.getId());
            if (!assignment.isPublished()) {
                throw new ForbiddenOperationException("Assignment is not published yet");
            }
        }
        if (!StringUtils.hasText(assignment.getStorageKey())) {
            throw new ResourceNotFoundException("This assignment has no attached file");
        }

        Resource resource = storageService.load(assignment.getStorageKey());
        String contentType = StringUtils.hasText(assignment.getAttachmentContentType())
                ? assignment.getAttachmentContentType()
                : "application/octet-stream";
        return new AssignmentAttachment(resource, AssignmentMapper.attachmentDisplayName(assignment), contentType);
    }

    @Transactional
    public void deleteAttachment(Long id, String currentUserEmail) {
        Assignment assignment = findAssignmentById(id);
        User currentUser = findUserByEmail(currentUserEmail);
        verifyCourseOwnerOrAdmin(assignment.getCourse(), currentUser, "remove attachments in");

        if (!StringUtils.hasText(assignment.getStorageKey())) {
            throw new ResourceNotFoundException("This assignment has no attached file");
        }

        storageService.delete(assignment.getStorageKey());
        assignment.setStorageKey(null);
        assignment.setAttachmentFileName(null);
        assignment.setAttachmentContentType(null);
        assignmentRepository.save(assignment);
    }

    @Transactional
    public void delete(Long id, String currentUserEmail) {
        Assignment assignment = findAssignmentById(id);
        User currentUser = findUserByEmail(currentUserEmail);
        verifyCourseOwnerOrAdmin(assignment.getCourse(), currentUser, "delete assignments in");

        if (StringUtils.hasText(assignment.getStorageKey())) {
            storageService.delete(assignment.getStorageKey());
        }
        assignmentRepository.delete(assignment);
    }

    @Transactional
    public AssignmentResponse publish(Long id, String currentUserEmail) {
        Assignment assignment = findAssignmentById(id);
        User currentUser = findUserByEmail(currentUserEmail);
        verifyCourseOwnerOrAdmin(assignment.getCourse(), currentUser, "publish assignments in");

        assignment.setPublished(true);
        Assignment saved = assignmentRepository.save(assignment);

        List<User> enrolledStudents = enrollmentRepository
                .findByCourseIdAndStatus(assignment.getCourse().getId(), EnrollmentStatus.ACTIVE)
                .stream()
                .map(Enrollment::getStudent)
                .toList();

        notificationService.notifyUsers(
                enrolledStudents,
                channel -> new DeadlineNotification(channel, saved.getTitle(), saved.getDueAt()),
                Set.of(ChannelType.IN_APP, ChannelType.EMAIL)
        );

        return assignmentMapper.toResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<AssignmentResponse> getUpcoming(String studentEmail) {
        User student = findUserByEmail(studentEmail);
        List<Long> courseIds = enrollmentRepository
                .findByStudentIdAndStatus(student.getId(), EnrollmentStatus.ACTIVE)
                .stream()
                .map(enrollment -> enrollment.getCourse().getId())
                .toList();

        if (courseIds.isEmpty()) {
            return List.of();
        }

        Instant now = Instant.now();
        Instant fourteenDaysLater = now.plus(14, ChronoUnit.DAYS);
        return assignmentRepository
                .findByCourseIdInAndPublishedTrueAndDueAtBetweenOrderByDueAtAsc(courseIds, now, fourteenDaysLater)
                .stream()
                .map(assignmentMapper::toResponse)
                .toList();
    }

    private void applyAttachment(Assignment assignment, StoredFile stored) {
        assignment.setStorageKey(stored.storageKey());
        assignment.setAttachmentFileName(stored.originalName());
        assignment.setAttachmentContentType(stored.contentType());
    }

    private void validateRequest(AssignmentRequest request, boolean requireFutureDueAt) {
        if (request == null || request.dueAt() == null) {
            throw new BadRequestException("Due date is required");
        }
        if (requireFutureDueAt && !request.dueAt().isAfter(Instant.now())) {
            throw new BadRequestException("Due date must be in the future");
        }
        if (request.maxMarks() == null || request.maxMarks() <= 0) {
            throw new BadRequestException("Max marks must be greater than 0");
        }
        if (request.latePenaltyPercent() != null
                && (request.latePenaltyPercent() < 0.0 || request.latePenaltyPercent() > 100.0)) {
            throw new BadRequestException("Late penalty percent must be between 0 and 100");
        }
    }

    private void verifyEnrolled(Long studentId, Long courseId) {
        if (!enrollmentService.isEnrolled(studentId, courseId)) {
            throw new ForbiddenOperationException("You must be enrolled in this course to access its assignments");
        }
    }

    private void verifyCourseOwnerOrAdmin(Course course, User user, String action) {
        if (!isAdminOrCourseOwner(course, user)) {
            throw new ForbiddenOperationException("You are not authorized to " + action + " this course");
        }
    }

    private boolean isAdminOrCourseOwner(Course course, User user) {
        boolean isAdmin = user.getRoles() != null && user.getRoles().stream()
                .anyMatch(role -> role.getName() == RoleName.ADMIN);
        boolean isOwner = course.getTeacher() != null
                && course.getTeacher().getId() != null
                && course.getTeacher().getId().equals(user.getId());
        return isAdmin || isOwner;
    }

    private Course findCourseById(Long courseId) {
        return courseRepository.findById(courseId)
                .orElseThrow(() -> new ResourceNotFoundException("Course not found with id: " + courseId));
    }

    private Assignment findAssignmentById(Long id) {
        return assignmentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Assignment not found with id: " + id));
    }

    private User findUserByEmail(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with email: " + email));
    }
}
