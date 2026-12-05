package com.educore.lms.quiz;

import java.time.Instant;
import java.util.List;

public record AttemptResultResponse(
        Long attemptId,
        Long quizId,
        String quizTitle,
        Long studentId,
        String studentName,
        int attemptNumber,
        Instant startedAt,
        Instant submittedAt,
        Double score,
        double totalMarks,
        Double percentage,
        String letterGrade,
        AttemptStatus status,
        boolean answersRevealed,
        List<AttemptAnswerResponse> answers
) {
}
