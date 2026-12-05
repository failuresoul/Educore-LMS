package com.educore.lms.submission;

import org.springframework.stereotype.Component;

@Component
public class SubmissionMapper {

    public SubmissionResponse toResponse(Submission submission) {
        return new SubmissionResponse(
                submission.getId(),
                submission.getAssignment() != null ? submission.getAssignment().getId() : null,
                submission.getAssignment() != null ? submission.getAssignment().getTitle() : null,
                submission.getAssignment() != null && submission.getAssignment().getCourse() != null
                        ? submission.getAssignment().getCourse().getId()
                        : null,
                submission.getAssignment() != null && submission.getAssignment().getCourse() != null
                        ? submission.getAssignment().getCourse().getCode()
                        : null,
                submission.getStudent() != null ? submission.getStudent().getId() : null,
                submission.getStudent() != null ? submission.getStudent().getFullName() : null,
                submission.getStudent() != null ? submission.getStudent().getEmail() : null,
                submission.getOriginalFileName(),
                submission.getSubmittedAt(),
                submission.isLate(),
                submission.getStatus(),
                submission.getMarksObtained(),
                submission.getFinalMarks(),
                submission.getLetterGrade(),
                submission.getFeedback(),
                submission.getGradedAt(),
                submission.getGradedBy() != null ? submission.getGradedBy().getId() : null,
                submission.getGradedBy() != null ? submission.getGradedBy().getFullName() : null
        );
    }
}
