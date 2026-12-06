package com.educore.lms.course;

import com.educore.lms.assignment.Assignment;
import com.educore.lms.assignment.AssignmentRepository;
import com.educore.lms.enrollment.EnrollmentRepository;
import com.educore.lms.forum.ForumThreadRepository;
import com.educore.lms.material.Material;
import com.educore.lms.material.MaterialRepository;
import com.educore.lms.notice.NoticeRepository;
import com.educore.lms.quiz.QuizAttemptRepository;
import com.educore.lms.quiz.QuizRepository;
import com.educore.lms.storage.StorageService;
import com.educore.lms.submission.Submission;
import com.educore.lms.submission.SubmissionRepository;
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
 * Deletes a course together with everything that references it, children before parents, so the
 * database foreign keys are never violated. Stored files are removed only after the transaction commits.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CourseContentCleaner {

    private final CourseRepository courseRepository;
    private final CourseModuleRepository courseModuleRepository;
    private final MaterialRepository materialRepository;
    private final AssignmentRepository assignmentRepository;
    private final SubmissionRepository submissionRepository;
    private final QuizRepository quizRepository;
    private final QuizAttemptRepository quizAttemptRepository;
    private final ForumThreadRepository forumThreadRepository;
    private final NoticeRepository noticeRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final StorageService storageService;

    @Transactional
    public void deleteCourse(Course course) {
        Long courseId = course.getId();
        List<String> storageKeys = new ArrayList<>();

        List<Submission> submissions = submissionRepository.findByAssignmentCourseId(courseId);
        submissions.forEach(s -> collect(storageKeys, s.getStorageKey()));
        submissionRepository.deleteAll(submissions);

        List<Assignment> assignments = assignmentRepository.findByCourseIdOrderByDueAtAsc(courseId);
        assignments.forEach(a -> collect(storageKeys, a.getStorageKey()));
        assignmentRepository.deleteAll(assignments);

        // Attempts cascade to their answers; quizzes cascade to questions and options
        quizAttemptRepository.deleteAll(quizAttemptRepository.findByQuizCourseId(courseId));
        quizRepository.deleteAll(quizRepository.findByCourseIdOrderByCreatedAtDesc(courseId));

        // Threads cascade to their posts
        forumThreadRepository.deleteAll(forumThreadRepository.findByCourseId(courseId));
        noticeRepository.deleteAll(noticeRepository.findByCourseId(courseId));
        enrollmentRepository.deleteAll(enrollmentRepository.findByCourseId(courseId));

        for (CourseModule module : courseModuleRepository.findByCourseIdOrderByPositionAsc(courseId)) {
            List<Material> materials = materialRepository.findByModuleIdOrderByCreatedAtAsc(module.getId());
            materials.forEach(m -> collect(storageKeys, m.getStorageKey()));
            materialRepository.deleteAll(materials);
        }
        materialRepository.flush();

        // Modules cascade from the course
        courseRepository.delete(course);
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
                log.warn("Could not delete stored file {} after course deletion: {}", key, ex.getMessage());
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
