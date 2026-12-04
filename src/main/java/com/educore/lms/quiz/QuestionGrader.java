package com.educore.lms.quiz;

import java.util.Set;

/**
 * Strategy interface for grading a {@link Question} based on selected option IDs.
 */
public interface QuestionGrader {

    QuestionType supports();

    double grade(Question question, Set<Long> selectedOptionIds);
}
