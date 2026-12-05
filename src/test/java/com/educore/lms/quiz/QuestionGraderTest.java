package com.educore.lms.quiz;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class QuestionGraderTest {

    private final SingleChoiceGrader singleChoiceGrader = new SingleChoiceGrader();
    private final TrueFalseGrader trueFalseGrader = new TrueFalseGrader();
    private final MultipleChoiceGrader multipleChoiceGrader = new MultipleChoiceGrader();

    @Test
    void singleChoice_correctOption_returnsFullMarks() {
        Question question = question(QuestionType.SINGLE_CHOICE, 5.0,
                option(1L, true), option(2L, false), option(3L, false));

        double marks = singleChoiceGrader.grade(question, Set.of(1L));

        assertThat(marks).isEqualTo(5.0);
    }

    @Test
    void singleChoice_wrongOption_returnsZero() {
        Question question = question(QuestionType.SINGLE_CHOICE, 5.0,
                option(1L, true), option(2L, false));

        double marks = singleChoiceGrader.grade(question, Set.of(2L));

        assertThat(marks).isEqualTo(0.0);
    }

    @Test
    void trueFalse_correctOption_returnsFullMarks() {
        Question question = question(QuestionType.TRUE_FALSE, 2.0,
                option(10L, true), option(11L, false));

        double marks = trueFalseGrader.grade(question, Set.of(10L));

        assertThat(marks).isEqualTo(2.0);
    }

    @Test
    void multipleChoice_partialCredit_returnsProportionalMarks() {
        // 2 correct options (1, 2) and 2 wrong options (3, 4), total 10 marks.
        // Selecting 1 correct (1) and 0 wrong => (1 - 0) / 2 * 10 = 5.0
        Question question = question(QuestionType.MULTIPLE_CHOICE, 10.0,
                option(1L, true), option(2L, true), option(3L, false), option(4L, false));

        double marks = multipleChoiceGrader.grade(question, Set.of(1L));

        assertThat(marks).isCloseTo(5.0, within(0.001));
    }

    @Test
    void multipleChoice_allWrong_returnsZero() {
        Question question = question(QuestionType.MULTIPLE_CHOICE, 10.0,
                option(1L, true), option(2L, true), option(3L, false), option(4L, false));

        double marks = multipleChoiceGrader.grade(question, Set.of(3L, 4L));

        assertThat(marks).isEqualTo(0.0);
    }

    private Question question(QuestionType type, double marks, QuestionOption... options) {
        return Question.builder()
                .text("Sample question")
                .type(type)
                .marks(marks)
                .position(1)
                .options(List.of(options))
                .build();
    }

    private QuestionOption option(Long id, boolean correct) {
        QuestionOption option = QuestionOption.builder()
                .text("Option " + id)
                .correct(correct)
                .position(id.intValue())
                .build();
        option.setId(id);
        return option;
    }
}
