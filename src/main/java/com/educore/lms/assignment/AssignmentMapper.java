package com.educore.lms.assignment;

import com.educore.lms.course.Course;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

@Component
public class AssignmentMapper {

    public Assignment toEntity(AssignmentRequest request, Course course) {
        return Assignment.builder()
                .title(request.title().trim())
                .instructions(request.instructions())
                .course(course)
                .dueAt(request.dueAt())
                .maxMarks(request.maxMarks())
                .allowLateSubmission(Boolean.TRUE.equals(request.allowLateSubmission()))
                .latePenaltyPercent(request.latePenaltyPercent() != null ? request.latePenaltyPercent() : 0.0)
                .published(false)
                .build();
    }

    public void updateEntity(Assignment assignment, AssignmentRequest request) {
        assignment.setTitle(request.title().trim());
        assignment.setInstructions(request.instructions());
        assignment.setDueAt(request.dueAt());
        assignment.setMaxMarks(request.maxMarks());
        if (request.allowLateSubmission() != null) {
            assignment.setAllowLateSubmission(request.allowLateSubmission());
        }
        if (request.latePenaltyPercent() != null) {
            assignment.setLatePenaltyPercent(request.latePenaltyPercent());
        }
    }

    public AssignmentResponse toResponse(Assignment assignment) {
        boolean hasAttachment = StringUtils.hasText(assignment.getStorageKey());
        // The file is served through a protected endpoint so the same access rules as the assignment apply.
        String attachmentUrl = hasAttachment && assignment.getId() != null
                ? "/api/assignments/" + assignment.getId() + "/attachment"
                : null;
        String attachmentFileName = hasAttachment ? attachmentDisplayName(assignment) : null;
        return new AssignmentResponse(
                assignment.getId(),
                assignment.getCourse() != null ? assignment.getCourse().getId() : null,
                assignment.getCourse() != null ? assignment.getCourse().getTitle() : null,
                assignment.getTitle(),
                assignment.getInstructions(),
                assignment.getDueAt(),
                assignment.getMaxMarks(),
                assignment.isAllowLateSubmission(),
                assignment.getLatePenaltyPercent(),
                assignment.isPublished(),
                attachmentUrl,
                attachmentFileName,
                assignment.getCreatedAt(),
                assignment.getUpdatedAt()
        );
    }

    /** Original filename, or a name derived from the storage key for attachments saved before names were stored. */
    static String attachmentDisplayName(Assignment assignment) {
        if (StringUtils.hasText(assignment.getAttachmentFileName())) {
            return assignment.getAttachmentFileName();
        }
        String key = assignment.getStorageKey();
        String name = key.substring(key.lastIndexOf('/') + 1);
        // Local storage prefixes stored names with "<uuid>_"
        int underscore = name.indexOf('_');
        if (underscore == 36) {
            name = name.substring(underscore + 1);
        }
        return StringUtils.hasText(name) ? name : "assignment-" + assignment.getId() + "-attachment";
    }
}
