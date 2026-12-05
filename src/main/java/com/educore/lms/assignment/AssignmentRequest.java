package com.educore.lms.assignment;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.Instant;

public record AssignmentRequest(
        @NotBlank(message = "Title is required")
        String title,

        String instructions,

        @NotNull(message = "Due date is required")
        Instant dueAt,

        @NotNull(message = "Max marks is required")
        @Positive(message = "Max marks must be greater than 0")
        Double maxMarks,

        Boolean allowLateSubmission,

        @Min(value = 0, message = "Late penalty percent must be at least 0")
        @Max(value = 100, message = "Late penalty percent must not exceed 100")
        Double latePenaltyPercent
) {
}
