package com.educore.lms.enrollment;

import java.net.URI;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/courses/{courseId:[0-9]+}")
@RequiredArgsConstructor
public class EnrollmentController {

    private final EnrollmentService enrollmentService;

    @PostMapping("/enroll")
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<EnrollmentResponse> enroll(
            @PathVariable Long courseId,
            Authentication authentication
    ) {
        EnrollmentResponse response = enrollmentService.enrollStudent(courseId, authentication.getName());
        URI location = URI.create("/api/courses/" + courseId + "/enroll");
        return ResponseEntity.created(location).body(response);
    }

    @DeleteMapping("/enroll")
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<Void> drop(
            @PathVariable Long courseId,
            Authentication authentication
    ) {
        enrollmentService.dropCourse(courseId, authentication.getName());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/students")
    @PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
    public ResponseEntity<List<EnrollmentResponse>> getStudents(
            @PathVariable Long courseId,
            Authentication authentication
    ) {
        return ResponseEntity.ok(enrollmentService.getCourseStudents(courseId, authentication.getName()));
    }
}
