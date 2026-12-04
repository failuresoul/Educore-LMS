package com.educore.lms.quiz;

public record OptionTeacherView(
        Long id,
        String text,
        boolean correct,
        int position
) {
}
