package com.educore.lms.course;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record CourseRequest(
        @NotBlank(message = "Course code is required")
        String code,

        @NotBlank(message = "Course title is required")
        String title,

        String description,

        @NotNull(message = "Course credit is required")
        @Positive(message = "Course credit must be greater than zero")
        Double credit,

        Boolean published
) {}
