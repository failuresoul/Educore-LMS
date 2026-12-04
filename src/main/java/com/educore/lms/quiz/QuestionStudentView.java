package com.educore.lms.quiz;

import java.util.List;

public record QuestionStudentView(
        Long id,
        String text,
        QuestionType type,
        double marks,
        int position,
        List<OptionStudentView> options
) {
}
