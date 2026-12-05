package com.educore.lms.progress;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/progress")
@RequiredArgsConstructor
public class ProgressController {

    private final ProgressService progressService;

    @GetMapping("/me")
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<StudentProgressResponse> getMyProgress(Authentication authentication) {
        return ResponseEntity.ok(progressService.getStudentProgress(authentication.getName()));
    }

    @GetMapping("/me/courses/{courseId:[0-9]+}")
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<CourseProgress> getMyCourseProgress(
            @PathVariable Long courseId,
            Authentication authentication
    ) {
        return ResponseEntity.ok(progressService.getStudentCourseProgress(courseId, authentication.getName()));
    }

    @GetMapping("/courses/{courseId:[0-9]+}/students")
    @PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
    public ResponseEntity<List<CourseStudentProgressRow>> getCourseStudentsProgress(
            @PathVariable Long courseId,
            Authentication authentication
    ) {
        return ResponseEntity.ok(progressService.getCourseStudentsProgress(courseId, authentication.getName()));
    }
}
