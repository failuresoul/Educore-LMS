package com.educore.lms.quiz;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.util.List;

public record QuestionRequest(
        @NotBlank(message = "Question text is required")
        String text,
        @NotNull(message = "Question type is required")
        QuestionType type,
        @Positive(message = "Question marks must be greater than zero")
        double marks,
        Integer position,
        @NotEmpty(message = "Question must have options")
        @Valid
        List<QuestionOptionRequest> options
) {
}
