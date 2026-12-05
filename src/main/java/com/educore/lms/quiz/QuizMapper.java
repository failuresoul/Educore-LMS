package com.educore.lms.quiz;

import com.educore.lms.course.Course;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class QuizMapper {

    public Quiz toQuizEntity(QuizRequest request, Course course) {
        return Quiz.builder()
                .title(request.title().trim())
                .instructions(request.instructions())
                .course(course)
                .opensAt(request.opensAt())
                .closesAt(request.closesAt())
                .timeLimitMinutes(request.timeLimitMinutes())
                .maxAttempts(request.maxAttempts() != null ? request.maxAttempts() : 1)
                .shuffleQuestions(Boolean.TRUE.equals(request.shuffleQuestions()))
                .published(false)
                .build();
    }

    public void updateQuizFromRequest(Quiz quiz, QuizRequest request) {
        quiz.setTitle(request.title().trim());
        quiz.setInstructions(request.instructions());
        quiz.setOpensAt(request.opensAt());
        quiz.setClosesAt(request.closesAt());
        quiz.setTimeLimitMinutes(request.timeLimitMinutes());
        if (request.maxAttempts() != null) {
            quiz.setMaxAttempts(request.maxAttempts());
        }
        if (request.shuffleQuestions() != null) {
            quiz.setShuffleQuestions(request.shuffleQuestions());
        }
    }

    public Question toQuestionEntity(QuestionRequest request, Quiz quiz, int position) {
        Question question = Question.builder()
                .quiz(quiz)
                .text(request.text().trim())
                .type(request.type())
                .marks(request.marks())
                .position(position)
                .build();
        populateOptions(question, request.options());
        return question;
    }

    public void updateQuestionFromRequest(Question question, QuestionRequest request) {
        question.setText(request.text().trim());
        question.setType(request.type());
        question.setMarks(request.marks());
        if (request.position() != null) {
            question.setPosition(request.position());
        }
        question.clearOptions();
        populateOptions(question, request.options());
    }

    public QuizTeacherView toTeacherView(Quiz quiz) {
        List<QuestionTeacherView> questionViews = quiz.getQuestions() == null
                ? List.of()
                : quiz.getQuestions().stream()
                        .map(this::toQuestionTeacherView)
                        .toList();

        return new QuizTeacherView(
                quiz.getId(),
                quiz.getCourse() != null ? quiz.getCourse().getId() : null,
                quiz.getCourse() != null ? quiz.getCourse().getTitle() : null,
                quiz.getTitle(),
                quiz.getInstructions(),
                quiz.getOpensAt(),
                quiz.getClosesAt(),
                quiz.getTimeLimitMinutes(),
                quiz.getMaxAttempts(),
                quiz.isShuffleQuestions(),
                quiz.isPublished(),
                quiz.getTotalMarks(),
                quiz.getCreatedAt(),
                quiz.getUpdatedAt(),
                questionViews
        );
    }

    public QuizStudentView toStudentView(Quiz quiz) {
        List<QuestionStudentView> questionViews = quiz.getQuestions() == null
                ? List.of()
                : quiz.getQuestions().stream()
                        .map(this::toQuestionStudentView)
                        .toList();

        return new QuizStudentView(
                quiz.getId(),
                quiz.getCourse() != null ? quiz.getCourse().getId() : null,
                quiz.getCourse() != null ? quiz.getCourse().getTitle() : null,
                quiz.getTitle(),
                quiz.getInstructions(),
                quiz.getOpensAt(),
                quiz.getClosesAt(),
                quiz.getTimeLimitMinutes(),
                quiz.getMaxAttempts(),
                quiz.isShuffleQuestions(),
                quiz.isPublished(),
                quiz.getTotalMarks(),
                questionViews
        );
    }

    public QuestionTeacherView toQuestionTeacherView(Question question) {
        List<OptionTeacherView> optionViews = question.getOptions() == null
                ? List.of()
                : question.getOptions().stream()
                        .map(option -> new OptionTeacherView(
                                option.getId(),
                                option.getText(),
                                option.isCorrect(),
                                option.getPosition()
                        ))
                        .toList();

        return new QuestionTeacherView(
                question.getId(),
                question.getText(),
                question.getType(),
                question.getMarks(),
                question.getPosition(),
                optionViews
        );
    }

    public QuestionStudentView toQuestionStudentView(Question question) {
        List<OptionStudentView> optionViews = question.getOptions() == null
                ? List.of()
                : question.getOptions().stream()
                        .map(option -> new OptionStudentView(
                                option.getId(),
                                option.getText(),
                                option.getPosition()
                        ))
                        .toList();

        return new QuestionStudentView(
                question.getId(),
                question.getText(),
                question.getType(),
                question.getMarks(),
                question.getPosition(),
                optionViews
        );
    }

    private void populateOptions(Question question, List<QuestionOptionRequest> optionRequests) {
        for (int i = 0; i < optionRequests.size(); i++) {
            QuestionOptionRequest optionRequest = optionRequests.get(i);
            int position = optionRequest.position() != null ? optionRequest.position() : i + 1;
            QuestionOption option = QuestionOption.builder()
                    .text(optionRequest.text().trim())
                    .correct(optionRequest.correct())
                    .position(position)
                    .build();
            question.addOption(option);
        }
    }
}
