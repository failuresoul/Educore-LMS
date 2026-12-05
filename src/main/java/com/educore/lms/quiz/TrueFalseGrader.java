package com.educore.lms.quiz;

import java.util.Set;
import org.springframework.stereotype.Component;

@Component
public class TrueFalseGrader implements QuestionGrader {

    @Override
    public QuestionType supports() {
        return QuestionType.TRUE_FALSE;
    }

    @Override
    public double grade(Question question, Set<Long> selectedOptionIds) {
        return QuestionGraderSupport.gradeExactSingle(question, selectedOptionIds);
    }
}
