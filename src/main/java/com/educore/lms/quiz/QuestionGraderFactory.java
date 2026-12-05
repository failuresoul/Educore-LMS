package com.educore.lms.quiz;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/** Design Pattern: Factory - the attempt service never uses if/else on question type. */
@Component
public class QuestionGraderFactory {

    private final Map<QuestionType, QuestionGrader> graders;

    public QuestionGraderFactory(List<QuestionGrader> graderList) {
        Map<QuestionType, QuestionGrader> map = new EnumMap<>(QuestionType.class);
        if (graderList != null) {
            for (QuestionGrader grader : graderList) {
                map.put(grader.supports(), grader);
            }
        }
        this.graders = map;
    }

    public QuestionGrader getGrader(QuestionType type) {
        if (type == null || !graders.containsKey(type)) {
            throw new IllegalStateException("No QuestionGrader registered for type: " + type);
        }
        return graders.get(type);
    }
}
