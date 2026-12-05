package com.educore.lms.quiz;

import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class QuizController {

    private final QuizService quizService;

    @GetMapping("/courses/{courseId:[0-9]+}/quizzes")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<List<QuizView>> getQuizzesByCourse(
            @PathVariable Long courseId,
            Authentication authentication
    ) {
        return ResponseEntity.ok(quizService.getQuizzesByCourse(courseId, authentication.getName()));
    }

    @PostMapping("/courses/{courseId:[0-9]+}/quizzes")
    @PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
    public ResponseEntity<QuizTeacherView> createQuiz(
            @PathVariable Long courseId,
            @Valid @RequestBody QuizRequest request,
            Authentication authentication
    ) {
        QuizTeacherView response = quizService.createQuiz(courseId, request, authentication.getName());
        URI location = URI.create("/api/quizzes/" + response.id());
        return ResponseEntity.created(location).body(response);
    }

    @GetMapping("/quizzes/{id:[0-9]+}")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<QuizView> getQuizById(
            @PathVariable Long id,
            Authentication authentication
    ) {
        return ResponseEntity.ok(quizService.getQuizById(id, authentication.getName()));
    }

    @PutMapping("/quizzes/{id:[0-9]+}")
    @PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
    public ResponseEntity<QuizTeacherView> updateQuiz(
            @PathVariable Long id,
            @Valid @RequestBody QuizRequest request,
            Authentication authentication
    ) {
        return ResponseEntity.ok(quizService.updateQuiz(id, request, authentication.getName()));
    }

    @DeleteMapping("/quizzes/{id:[0-9]+}")
    @PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
    public ResponseEntity<Void> deleteQuiz(
            @PathVariable Long id,
            Authentication authentication
    ) {
        quizService.deleteQuiz(id, authentication.getName());
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/quizzes/{id:[0-9]+}/publish")
    @PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
    public ResponseEntity<QuizTeacherView> publishQuiz(
            @PathVariable Long id,
            @RequestParam(required = false) Boolean published,
            Authentication authentication
    ) {
        return ResponseEntity.ok(quizService.publishQuiz(id, published, authentication.getName()));
    }

    @PostMapping("/quizzes/{id:[0-9]+}/questions")
    @PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
    public ResponseEntity<QuestionTeacherView> addQuestion(
            @PathVariable Long id,
            @Valid @RequestBody QuestionRequest request,
            Authentication authentication
    ) {
        QuestionTeacherView response = quizService.addQuestion(id, request, authentication.getName());
        URI location = URI.create("/api/questions/" + response.id());
        return ResponseEntity.created(location).body(response);
    }

    @PutMapping("/questions/{qid:[0-9]+}")
    @PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
    public ResponseEntity<QuestionTeacherView> updateQuestion(
            @PathVariable Long qid,
            @Valid @RequestBody QuestionRequest request,
            Authentication authentication
    ) {
        return ResponseEntity.ok(quizService.updateQuestion(qid, request, authentication.getName()));
    }

    @DeleteMapping("/questions/{qid:[0-9]+}")
    @PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
    public ResponseEntity<Void> deleteQuestion(
            @PathVariable Long qid,
            Authentication authentication
    ) {
        quizService.deleteQuestion(qid, authentication.getName());
        return ResponseEntity.noContent().build();
    }
}
