package com.educore.lms.quiz;

import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class QuizAttemptController {

    private final QuizAttemptService quizAttemptService;

    @PostMapping("/quizzes/{id}/attempts")
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<StartAttemptResponse> startAttempt(
            @PathVariable Long id,
            Authentication authentication
    ) {
        StartAttemptResponse response = quizAttemptService.startAttempt(id, authentication.getName());
        URI location = URI.create("/api/attempts/" + response.attemptId());
        return ResponseEntity.created(location).body(response);
    }

    @PostMapping("/attempts/{attemptId}/submit")
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<AttemptResultResponse> submitAttempt(
            @PathVariable Long attemptId,
            @RequestBody(required = false) Map<Long, Set<Long>> answers,
            Authentication authentication
    ) {
        return ResponseEntity.ok(quizAttemptService.submitAttempt(attemptId, answers, authentication.getName()));
    }

    @GetMapping("/attempts/{attemptId}")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<AttemptResultResponse> getAttempt(
            @PathVariable Long attemptId,
            Authentication authentication
    ) {
        return ResponseEntity.ok(quizAttemptService.getAttempt(attemptId, authentication.getName()));
    }

    @GetMapping("/quizzes/{id}/attempts/me")
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<List<AttemptResultResponse>> getMyAttempts(
            @PathVariable Long id,
            Authentication authentication
    ) {
        return ResponseEntity.ok(quizAttemptService.getMyAttempts(id, authentication.getName()));
    }

    @GetMapping("/quizzes/{id}/attempts")
    @PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
    public ResponseEntity<List<AttemptResultResponse>> getQuizAttempts(
            @PathVariable Long id,
            Authentication authentication
    ) {
        return ResponseEntity.ok(quizAttemptService.getQuizAttempts(id, authentication.getName()));
    }
}
