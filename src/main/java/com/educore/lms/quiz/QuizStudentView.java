package com.educore.lms.quiz;

import java.time.Instant;
import java.util.List;

public record QuizStudentView(
        Long id,
        Long courseId,
        String courseTitle,
        String title,
        String instructions,
        Instant opensAt,
        Instant closesAt,
        Integer timeLimitMinutes,
        int maxAttempts,
        boolean shuffleQuestions,
        boolean published,
        double totalMarks,
        List<QuestionStudentView> questions
) implements QuizView {
}
