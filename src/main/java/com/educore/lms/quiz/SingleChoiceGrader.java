package com.educore.lms.quiz;

import java.util.Set;
import org.springframework.stereotype.Component;

@Component
public class SingleChoiceGrader implements QuestionGrader {

    @Override
    public QuestionType supports() {
        return QuestionType.SINGLE_CHOICE;
    }

    @Override
    public double grade(Question question, Set<Long> selectedOptionIds) {
        return QuestionGraderSupport.gradeExactSingle(question, selectedOptionIds);
    }
}
