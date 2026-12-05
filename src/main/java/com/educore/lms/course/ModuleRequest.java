package com.educore.lms.course;

import jakarta.validation.constraints.NotBlank;

public record ModuleRequest(
        @NotBlank(message = "Module title is required")
        String title,

        String description,

        Integer position
) {}
