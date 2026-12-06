package com.educore.lms.submission;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SubmissionRepository extends JpaRepository<Submission, Long> {

    Optional<Submission> findByAssignmentIdAndStudentId(Long assignmentId, Long studentId);

    List<Submission> findByAssignmentIdOrderBySubmittedAtDesc(Long assignmentId);

    List<Submission> findByAssignmentCourseTeacherIdAndStatusOrderBySubmittedAtAsc(
            Long teacherId,
            SubmissionStatus status
    );

    List<Submission> findByStatusOrderBySubmittedAtAsc(SubmissionStatus status);

    long countByAssignmentCourseTeacherIdAndStatus(Long teacherId, SubmissionStatus status);

    List<Submission> findByStudentIdAndAssignmentCourseId(Long studentId, Long courseId);

    List<Submission> findByAssignmentCourseId(Long courseId);

    List<Submission> findByStudentId(Long studentId);

    List<Submission> findByGradedById(Long gradedById);
}
