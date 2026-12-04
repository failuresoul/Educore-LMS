package com.educore.lms.submission;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record GradeSubmissionRequest(
        @NotNull(message = "Marks obtained is required")
        @Min(value = 0, message = "Marks obtained must be at least 0")
        Double marksObtained,
        String feedback
) {
}
