package com.educore.lms.admin;

import com.educore.lms.common.exception.BadRequestException;
import com.educore.lms.course.CourseRepository;
import com.educore.lms.enrollment.EnrollmentRepository;
import com.educore.lms.forum.ForumPost;
import com.educore.lms.forum.ForumPostRepository;
import com.educore.lms.forum.ForumThreadRepository;
import com.educore.lms.material.Material;
import com.educore.lms.material.MaterialRepository;
import com.educore.lms.notice.NoticeRepository;
import com.educore.lms.notification.AppNotificationRepository;
import com.educore.lms.quiz.QuizAttemptRepository;
import com.educore.lms.storage.StorageService;
import com.educore.lms.submission.Submission;
import com.educore.lms.submission.SubmissionRepository;
import com.educore.lms.user.User;
import com.educore.lms.user.UserRepository;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.StringUtils;

/**
 * Deletes a user together with the records that reference them (enrollments, submissions, quiz attempts,
 * forum activity, notices, notifications), so the database foreign keys are never violated.
 * Teachers who still own courses are refused: their courses must be deleted first.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class UserContentCleaner {

    private final UserRepository userRepository;
    private final CourseRepository courseRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final SubmissionRepository submissionRepository;
    private final QuizAttemptRepository quizAttemptRepository;
    private final ForumThreadRepository forumThreadRepository;
    private final ForumPostRepository forumPostRepository;
    private final NoticeRepository noticeRepository;
    private final AppNotificationRepository appNotificationRepository;
    private final MaterialRepository materialRepository;
    private final StorageService storageService;

    @Transactional
    public void deleteUser(User user) {
        Long userId = user.getId();
        int ownedCourses = courseRepository.findByTeacherId(userId).size();
        if (ownedCourses > 0) {
            throw new BadRequestException("This teacher still owns " + ownedCourses + " course"
                    + (ownedCourses == 1 ? "" : "s")
                    + ". Delete those courses first, or disable the account instead.");
        }

        List<String> storageKeys = new ArrayList<>();

        // Keep grades given by this user, but drop the reference to them
        for (Submission graded : submissionRepository.findByGradedById(userId)) {
            graded.setGradedBy(null);
        }
        List<Submission> ownSubmissions = submissionRepository.findByStudentId(userId);
        ownSubmissions.forEach(s -> collect(storageKeys, s.getStorageKey()));
        submissionRepository.deleteAll(ownSubmissions);

        quizAttemptRepository.deleteAll(quizAttemptRepository.findByStudentId(userId));
        enrollmentRepository.deleteAll(enrollmentRepository.findByStudentId(userId));

        // Replies by this user in other people's threads, then their own threads (which cascade to replies)
        List<ForumPost> ownPosts = forumPostRepository.findByAuthorId(userId).stream()
                .filter(p -> p.getThread() == null || p.getThread().getAuthor() == null
                        || !userId.equals(p.getThread().getAuthor().getId()))
                .toList();
        forumPostRepository.deleteAll(ownPosts);
        forumThreadRepository.deleteAll(forumThreadRepository.findByAuthorId(userId));

        noticeRepository.deleteAll(noticeRepository.findByAuthorId(userId));
        appNotificationRepository.deleteAll(appNotificationRepository.findByRecipientId(userId));

        // Materials this user uploaded into someone else's course stay, credited to that course's teacher
        for (Material material : materialRepository.findByUploadedById(userId)) {
            material.setUploadedBy(material.getModule().getCourse().getTeacher());
        }

        userRepository.delete(user);
        deleteFilesAfterCommit(storageKeys);
    }

    private void collect(List<String> keys, String key) {
        if (StringUtils.hasText(key)) {
            keys.add(key);
        }
    }

    private void deleteFilesAfterCommit(List<String> storageKeys) {
        if (storageKeys.isEmpty()) {
            return;
        }
        Runnable cleanup = () -> storageKeys.forEach(key -> {
            try {
                storageService.delete(key);
            } catch (RuntimeException ex) {
                log.warn("Could not delete stored file {} after user deletion: {}", key, ex.getMessage());
            }
        });
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    cleanup.run();
                }
            });
        } else {
            cleanup.run();
        }
    }
}
