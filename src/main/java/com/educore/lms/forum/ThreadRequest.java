package com.educore.lms.forum;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ThreadRequest(
        @NotBlank(message = "Thread title is required")
        @Size(max = 200, message = "Thread title must be at most 200 characters")
        String title,
        @NotBlank(message = "Thread body is required")
        @Size(max = 20000, message = "Thread body must be at most 20000 characters")
        String body,
        ThreadType type
) {
}
