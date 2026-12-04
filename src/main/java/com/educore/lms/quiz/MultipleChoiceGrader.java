package com.educore.lms.quiz;

import java.util.Set;
import org.springframework.stereotype.Component;

@Component
public class MultipleChoiceGrader implements QuestionGrader {

    @Override
    public QuestionType supports() {
        return QuestionType.MULTIPLE_CHOICE;
    }

    @Override
    public double grade(Question question, Set<Long> selectedOptionIds) {
        if (question == null || selectedOptionIds == null || selectedOptionIds.isEmpty()) {
            return 0.0;
        }
        Set<Long> correctIds = QuestionGraderSupport.correctOptionIds(question);
        if (correctIds.isEmpty()) {
            return 0.0;
        }

        long correctSelected = selectedOptionIds.stream()
                .filter(correctIds::contains)
                .count();
        long wrongSelected = selectedOptionIds.stream()
                .filter(id -> !correctIds.contains(id))
                .count();

        double ratio = (double) (correctSelected - wrongSelected) / correctIds.size();
        return Math.max(0.0, ratio * question.getMarks());
    }
}
