package com.educore.lms.quiz;

import jakarta.validation.constraints.NotBlank;

public record QuestionOptionRequest(
        @NotBlank(message = "Option text is required")
        String text,
        boolean correct,
        Integer position
) {
}
