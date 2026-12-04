package com.educore.lms.forum;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record PostRequest(
        @NotBlank(message = "Post body is required")
        @Size(max = 20000, message = "Post body must be at most 20000 characters")
        String body
) {
}
