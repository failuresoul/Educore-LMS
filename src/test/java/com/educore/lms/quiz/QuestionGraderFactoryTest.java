package com.educore.lms.quiz;

import java.util.List;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class QuestionGraderFactoryTest {

    @Test
    void getGrader_allQuestionTypes_returnsExpectedGrader() {
        QuestionGraderFactory factory = new QuestionGraderFactory(List.of(
                new SingleChoiceGrader(),
                new TrueFalseGrader(),
                new MultipleChoiceGrader()
        ));

        assertThat(factory.getGrader(QuestionType.SINGLE_CHOICE)).isInstanceOf(SingleChoiceGrader.class);
        assertThat(factory.getGrader(QuestionType.TRUE_FALSE)).isInstanceOf(TrueFalseGrader.class);
        assertThat(factory.getGrader(QuestionType.MULTIPLE_CHOICE)).isInstanceOf(MultipleChoiceGrader.class);
    }

    @Test
    void getGrader_missingType_throwsIllegalStateException() {
        QuestionGraderFactory factory = new QuestionGraderFactory(List.of(new SingleChoiceGrader()));

        assertThatThrownBy(() -> factory.getGrader(QuestionType.MULTIPLE_CHOICE))
                .isInstanceOf(IllegalStateException.class);
    }
}
