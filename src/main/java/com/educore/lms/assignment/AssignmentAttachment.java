package com.educore.lms.assignment;

import org.springframework.core.io.Resource;

/**
 * Payload returned when streaming the teacher's attachment of an assignment.
 */
public record AssignmentAttachment(
        Resource resource,
        String filename,
        String contentType
) {
}
