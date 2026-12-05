package com.educore.lms.quiz;

import java.util.List;

public record QuestionTeacherView(
        Long id,
        String text,
        QuestionType type,
        double marks,
        int position,
        List<OptionTeacherView> options
) {
}
