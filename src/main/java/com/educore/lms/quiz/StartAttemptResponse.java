package com.educore.lms.quiz;

import java.time.Instant;

public record StartAttemptResponse(
        Long attemptId,
        Instant startedAt,
        Instant deadline,
        QuizStudentView quiz
) {
}
