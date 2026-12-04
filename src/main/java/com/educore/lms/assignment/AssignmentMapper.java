package com.educore.lms.assignment;

import com.educore.lms.course.Course;
import com.educore.lms.storage.StorageService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class AssignmentMapper {

    private final StorageService storageService;

    public Assignment toEntity(AssignmentRequest request, Course course, String storageKey) {
        return Assignment.builder()
                .title(request.title().trim())
                .instructions(request.instructions())
                .course(course)
                .dueAt(request.dueAt())
                .maxMarks(request.maxMarks())
                .allowLateSubmission(Boolean.TRUE.equals(request.allowLateSubmission()))
                .latePenaltyPercent(request.latePenaltyPercent() != null ? request.latePenaltyPercent() : 0.0)
                .published(false)
                .storageKey(storageKey)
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
        String attachmentUrl = assignment.getStorageKey() != null
                ? storageService.publicUrl(assignment.getStorageKey())
                : null;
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
                assignment.getCreatedAt(),
                assignment.getUpdatedAt()
        );
    }
}
