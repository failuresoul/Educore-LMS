package com.educore.lms.quiz;

import java.util.Set;

public record AttemptAnswerResponse(
        Long questionId,
        Set<Long> selectedOptionIds,
        double marksAwarded,
        Set<Long> correctOptionIds
) {
}
