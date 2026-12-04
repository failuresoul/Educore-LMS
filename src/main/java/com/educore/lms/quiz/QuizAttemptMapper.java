package com.educore.lms.quiz;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

@Component
public class QuizAttemptMapper {

    public AttemptResultResponse toResultResponse(QuizAttempt attempt, boolean revealCorrectAnswers) {
        Quiz quiz = attempt.getQuiz();
        Map<Long, Set<Long>> correctByQuestion = revealCorrectAnswers && quiz.getQuestions() != null
                ? quiz.getQuestions().stream()
                        .collect(Collectors.toMap(Question::getId, QuestionGraderSupport::correctOptionIds))
                : Map.of();

        List<AttemptAnswerResponse> answerResponses = attempt.getAnswers() == null
                ? List.of()
                : attempt.getAnswers().stream()
                        .map(answer -> new AttemptAnswerResponse(
                                answer.getQuestionId(),
                                answer.getSelectedOptionIds(),
                                answer.getMarksAwarded(),
                                revealCorrectAnswers ? correctByQuestion.getOrDefault(answer.getQuestionId(), Set.of()) : null
                        ))
                        .toList();

        return new AttemptResultResponse(
                attempt.getId(),
                quiz.getId(),
                quiz.getTitle(),
                attempt.getStudent().getId(),
                attempt.getStudent().getFullName(),
                attempt.getAttemptNumber(),
                attempt.getStartedAt(),
                attempt.getSubmittedAt(),
                attempt.getScore(),
                quiz.getTotalMarks(),
                attempt.getPercentage(),
                attempt.getLetterGrade(),
                attempt.getStatus(),
                revealCorrectAnswers,
                answerResponses
        );
    }
}
