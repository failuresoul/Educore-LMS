package com.educore.lms.quiz;

import java.time.Instant;
import java.util.List;

public record QuizTeacherView(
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
        Instant createdAt,
        Instant updatedAt,
        List<QuestionTeacherView> questions
) implements QuizView {
}
