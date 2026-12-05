package com.educore.lms.submission;

import com.educore.lms.assignment.Assignment;
import com.educore.lms.assignment.AssignmentRepository;
import com.educore.lms.common.exception.BadRequestException;
import com.educore.lms.common.exception.ForbiddenOperationException;
import com.educore.lms.common.exception.ResourceNotFoundException;
import com.educore.lms.common.util.GradeScale;
import com.educore.lms.course.Course;
import com.educore.lms.enrollment.EnrollmentRepository;
import com.educore.lms.enrollment.EnrollmentStatus;
import com.educore.lms.notification.ChannelType;
import com.educore.lms.notification.GradeNotification;
import com.educore.lms.notification.NotificationService;
import com.educore.lms.storage.StorageService;
import com.educore.lms.storage.StoredFile;
import com.educore.lms.user.RoleName;
import com.educore.lms.user.User;
import com.educore.lms.user.UserRepository;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

/**
 * Design Pattern: Singleton - Spring-managed singleton service for assignment submissions and grading.
 */
@Service
@RequiredArgsConstructor
public class SubmissionService {

    private final SubmissionRepository submissionRepository;
    private final AssignmentRepository assignmentRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final UserRepository userRepository;
    private final StorageService storageService;
    private final NotificationService notificationService;
    private final SubmissionMapper submissionMapper;
    private final MeterRegistry meterRegistry;

    @Transactional
    public SubmissionResponse submit(Long assignmentId, MultipartFile file, String studentEmail) {
        Assignment assignment = findAssignmentById(assignmentId);
        User student = findUserByEmail(studentEmail);

        if (!isActivelyEnrolled(student.getId(), assignment.getCourse().getId())) {
            throw new ForbiddenOperationException("You must be enrolled in this course to submit this assignment");
        }
        if (!assignment.isPublished()) {
            throw new BadRequestException("Cannot submit to an unpublished assignment");
        }
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("Submission file is required");
        }

        Instant now = Instant.now();
        boolean isLate = assignment.getDueAt() != null && now.isAfter(assignment.getDueAt());
        if (isLate && !assignment.isAllowLateSubmission()) {
            throw new BadRequestException("Submission deadline has passed and late submissions are not allowed");
        }

        Optional<Submission> existingOpt = submissionRepository.findByAssignmentIdAndStudentId(assignmentId, student.getId());
        if (existingOpt.isPresent()) {
            Submission existing = existingOpt.get();
            if (existing.getStatus() != SubmissionStatus.SUBMITTED) {
                throw new BadRequestException("Cannot resubmit an assignment that has already been graded");
            }
            if (isLate) {
                throw new BadRequestException("Resubmission is only allowed before the deadline");
            }

            StoredFile stored = storageService.store(file, "submissions/assignment-" + assignmentId);
            String oldStorageKey = existing.getStorageKey();
            if (StringUtils.hasText(oldStorageKey)) {
                storageService.delete(oldStorageKey);
            }

            existing.setStorageKey(stored.storageKey());
            existing.setOriginalFileName(stored.originalName());
            existing.setContentType(stored.contentType());
            existing.setSubmittedAt(now);
            existing.setLate(false);
            existing.setStatus(SubmissionStatus.SUBMITTED);

            Submission saved = submissionRepository.save(existing);
            return submissionMapper.toResponse(saved);
        }

        StoredFile stored = storageService.store(file, "submissions/assignment-" + assignmentId);
        Submission submission = Submission.builder()
                .assignment(assignment)
                .student(student)
                .storageKey(stored.storageKey())
                .originalFileName(stored.originalName())
                .contentType(stored.contentType())
                .submittedAt(now)
                .late(isLate)
                .status(SubmissionStatus.SUBMITTED)
                .build();

        Submission saved = submissionRepository.save(submission);
        meterRegistry.counter("educore.submissions.created").increment();
        return submissionMapper.toResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<SubmissionResponse> getSubmissionsForAssignment(Long assignmentId, String currentUserEmail) {
        Assignment assignment = findAssignmentById(assignmentId);
        User currentUser = findUserByEmail(currentUserEmail);
        Course course = assignment.getCourse();

        if (isAdminOrCourseOwner(course, currentUser)) {
            return submissionRepository.findByAssignmentIdOrderBySubmittedAtDesc(assignmentId).stream()
                    .map(submissionMapper::toResponse)
                    .toList();
        }

        if (!isActivelyEnrolled(currentUser.getId(), course.getId())) {
            throw new ForbiddenOperationException("You are not authorized to view submissions for this assignment");
        }

        return submissionRepository.findByAssignmentIdAndStudentId(assignmentId, currentUser.getId())
                .map(submission -> List.of(submissionMapper.toResponse(submission)))
                .orElseGet(List::of);
    }

    @Transactional(readOnly = true)
    public SubmissionDownload downloadSubmission(Long submissionId, String currentUserEmail) {
        Submission submission = findSubmissionById(submissionId);
        User currentUser = findUserByEmail(currentUserEmail);

        Course course = submission.getAssignment().getCourse();
        boolean isOwnerOrAdmin = isAdminOrCourseOwner(course, currentUser);
        boolean isSubmittingStudent = submission.getStudent() != null
                && submission.getStudent().getId() != null
                && submission.getStudent().getId().equals(currentUser.getId());

        if (!isOwnerOrAdmin && !isSubmittingStudent) {
            throw new ForbiddenOperationException("You are not authorized to download this submission");
        }

        Resource resource = storageService.load(submission.getStorageKey());
        String contentType = StringUtils.hasText(submission.getContentType())
                ? submission.getContentType()
                : "application/octet-stream";

        return new SubmissionDownload(resource, submission.getOriginalFileName(), contentType);
    }

    @Transactional
    public SubmissionResponse gradeSubmission(
            Long submissionId,
            GradeSubmissionRequest request,
            String graderEmail
    ) {
        Submission submission = findSubmissionById(submissionId);
        User grader = findUserByEmail(graderEmail);
        Assignment assignment = submission.getAssignment();

        if (!isAdminOrCourseOwner(assignment.getCourse(), grader)) {
            throw new ForbiddenOperationException("You are not authorized to grade submissions for this course");
        }

        if (request == null || request.marksObtained() == null
                || request.marksObtained() < 0.0
                || request.marksObtained() > assignment.getMaxMarks()) {
            throw new BadRequestException("Marks obtained must be between 0 and " + assignment.getMaxMarks());
        }

        double rawMarks = request.marksObtained();
        double finalMarks = submission.isLate()
                ? rawMarks * (1.0 - assignment.getLatePenaltyPercent() / 100.0)
                : rawMarks;
        finalMarks = Math.round(finalMarks * 100.0) / 100.0;

        double percent = assignment.getMaxMarks() > 0.0
                ? Math.max(0.0, Math.min(100.0, (finalMarks / assignment.getMaxMarks()) * 100.0))
                : 0.0;
        String letter = GradeScale.INSTANCE.letterFor(percent);

        submission.setMarksObtained(rawMarks);
        submission.setFinalMarks(finalMarks);
        submission.setLetterGrade(letter);
        submission.setFeedback(request.feedback());
        submission.setStatus(SubmissionStatus.GRADED);
        submission.setGradedAt(Instant.now());
        submission.setGradedBy(grader);

        Submission saved = submissionRepository.save(submission);

        notificationService.notifyUsers(
                List.of(saved.getStudent()),
                channel -> new GradeNotification(channel, assignment.getTitle(), saved.getFinalMarks(), saved.getLetterGrade()),
                Set.of(ChannelType.IN_APP, ChannelType.EMAIL)
        );

        return submissionMapper.toResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<SubmissionResponse> getPendingSubmissions(String currentUserEmail) {
        User user = findUserByEmail(currentUserEmail);

        List<Submission> pending;
        if (isAdmin(user)) {
            pending = submissionRepository.findByStatusOrderBySubmittedAtAsc(SubmissionStatus.SUBMITTED);
        } else {
            pending = submissionRepository.findByAssignmentCourseTeacherIdAndStatusOrderBySubmittedAtAsc(
                    user.getId(),
                    SubmissionStatus.SUBMITTED
            );
        }

        return pending.stream()
                .map(submissionMapper::toResponse)
                .toList();
    }

    private boolean isActivelyEnrolled(Long studentId, Long courseId) {
        return enrollmentRepository.existsByStudentIdAndCourseIdAndStatus(
                studentId, courseId, EnrollmentStatus.ACTIVE);
    }

    private boolean isAdminOrCourseOwner(Course course, User user) {
        return isAdmin(user) || isTeacherOwner(course, user);
    }

    private boolean isTeacherOwner(Course course, User user) {
        return course != null
                && course.getTeacher() != null
                && user != null
                && course.getTeacher().getId() != null
                && course.getTeacher().getId().equals(user.getId());
    }

    private boolean isAdmin(User user) {
        return user != null
                && user.getRoles() != null
                && user.getRoles().stream().anyMatch(role -> role.getName() == RoleName.ADMIN);
    }

    private Assignment findAssignmentById(Long assignmentId) {
        return assignmentRepository.findById(assignmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Assignment not found with id: " + assignmentId));
    }

    private Submission findSubmissionById(Long submissionId) {
        return submissionRepository.findById(submissionId)
                .orElseThrow(() -> new ResourceNotFoundException("Submission not found with id: " + submissionId));
    }

    private User findUserByEmail(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with email: " + email));
    }
}
