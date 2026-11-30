package com.educore.lms.common.exception;

import org.springframework.context.annotation.Profile;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@Profile("test")
@RestController
class TestExceptionController {

    @GetMapping("/api/test-errors/protected")
    String protectedEndpoint() {
        return "ok";
    }

    @GetMapping("/api/admin/test-only")
    String adminUrlEndpoint() {
        return "admin-ok";
    }

    @GetMapping("/api/test-errors/admin-method")
    @PreAuthorize("hasRole('ADMIN')")
    String adminMethodEndpoint() {
        return "admin-method-ok";
    }

    @GetMapping("/api/test-errors/not-found")
    String notFoundEndpoint() {
        throw new ResourceNotFoundException("Course 999 was not found");
    }

    @GetMapping("/api/test-errors/unexpected")
    String unexpectedEndpoint() {
        throw new RuntimeException("Sensitive internal database detail");
    }
}
