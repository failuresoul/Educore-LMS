package com.educore.lms.quiz;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import java.time.Instant;

public record QuizRequest(
        @NotBlank(message = "Quiz title is required")
        String title,
        String instructions,
        Instant opensAt,
        Instant closesAt,
        @Positive(message = "Time limit must be positive")
        Integer timeLimitMinutes,
        @Min(value = 1, message = "Max attempts must be at least 1")
        Integer maxAttempts,
        Boolean shuffleQuestions
) {
}
