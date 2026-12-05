package com.educore.lms.quiz;

import java.util.Set;
import java.util.stream.Collectors;

final class QuestionGraderSupport {

    private QuestionGraderSupport() {
    }

    static Set<Long> correctOptionIds(Question question) {
        if (question == null || question.getOptions() == null) {
            return Set.of();
        }
        return question.getOptions().stream()
                .filter(QuestionOption::isCorrect)
                .map(QuestionOption::getId)
                .collect(Collectors.toSet());
    }

    static double gradeExactSingle(Question question, Set<Long> selectedOptionIds) {
        if (question == null || selectedOptionIds == null || selectedOptionIds.size() != 1) {
            return 0.0;
        }
        Set<Long> correctIds = correctOptionIds(question);
        if (correctIds.size() != 1) {
            return 0.0;
        }
        Long chosen = selectedOptionIds.iterator().next();
        return correctIds.contains(chosen) ? question.getMarks() : 0.0;
    }
}
