package com.educore.lms.assignment;

import jakarta.validation.Valid;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.InvalidMediaTypeException;
import org.springframework.http.MediaType;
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
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class AssignmentController {

    private final AssignmentService assignmentService;

    @GetMapping("/courses/{courseId}/assignments")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<List<AssignmentResponse>> listByCourse(
            @PathVariable Long courseId,
            Authentication authentication
    ) {
        return ResponseEntity.ok(assignmentService.listByCourse(courseId, authentication.getName()));
    }

    @GetMapping("/assignments/{id:[0-9]+}")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<AssignmentResponse> getById(
            @PathVariable Long id,
            Authentication authentication
    ) {
        return ResponseEntity.ok(assignmentService.getById(id, authentication.getName()));
    }

    @GetMapping("/assignments/{id:[0-9]+}/attachment")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<Resource> downloadAttachment(
            @PathVariable Long id,
            Authentication authentication
    ) {
        AssignmentAttachment attachment = assignmentService.downloadAttachment(id, authentication.getName());
        MediaType mediaType;
        try {
            mediaType = MediaType.parseMediaType(attachment.contentType());
        } catch (InvalidMediaTypeException ex) {
            mediaType = MediaType.APPLICATION_OCTET_STREAM;
        }
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename(attachment.filename(), StandardCharsets.UTF_8)
                .build();

        return ResponseEntity.ok()
                .contentType(mediaType)
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .body(attachment.resource());
    }

    @PostMapping(value = "/courses/{courseId}/assignments", consumes = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
    public ResponseEntity<AssignmentResponse> createJson(
            @PathVariable Long courseId,
            @Valid @RequestBody AssignmentRequest request,
            Authentication authentication
    ) {
        AssignmentResponse response = assignmentService.create(courseId, request, null, authentication.getName());
        URI location = URI.create("/api/assignments/" + response.id());
        return ResponseEntity.created(location).body(response);
    }

    @PostMapping(value = "/courses/{courseId}/assignments", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
    public ResponseEntity<AssignmentResponse> createMultipart(
            @PathVariable Long courseId,
            @Valid @RequestPart("assignment") AssignmentRequest request,
            @RequestPart(value = "file", required = false) MultipartFile file,
            Authentication authentication
    ) {
        AssignmentResponse response = assignmentService.create(courseId, request, file, authentication.getName());
        URI location = URI.create("/api/assignments/" + response.id());
        return ResponseEntity.created(location).body(response);
    }

    @PutMapping(value = "/assignments/{id:[0-9]+}", consumes = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
    public ResponseEntity<AssignmentResponse> updateJson(
            @PathVariable Long id,
            @Valid @RequestBody AssignmentRequest request,
            Authentication authentication
    ) {
        return ResponseEntity.ok(assignmentService.update(id, request, null, authentication.getName()));
    }

    @PutMapping(value = "/assignments/{id:[0-9]+}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
    public ResponseEntity<AssignmentResponse> updateMultipart(
            @PathVariable Long id,
            @Valid @RequestPart("assignment") AssignmentRequest request,
            @RequestPart(value = "file", required = false) MultipartFile file,
            Authentication authentication
    ) {
        return ResponseEntity.ok(assignmentService.update(id, request, file, authentication.getName()));
    }

    @DeleteMapping("/assignments/{id:[0-9]+}")
    @PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
    public ResponseEntity<Void> delete(
            @PathVariable Long id,
            Authentication authentication
    ) {
        assignmentService.delete(id, authentication.getName());
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/assignments/{id:[0-9]+}/attachment")
    @PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
    public ResponseEntity<Void> deleteAttachment(
            @PathVariable Long id,
            Authentication authentication
    ) {
        assignmentService.deleteAttachment(id, authentication.getName());
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/assignments/{id:[0-9]+}/publish")
    @PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
    public ResponseEntity<AssignmentResponse> publish(
            @PathVariable Long id,
            Authentication authentication
    ) {
        return ResponseEntity.ok(assignmentService.publish(id, authentication.getName()));
    }

    @GetMapping("/assignments/upcoming")
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<List<AssignmentResponse>> getUpcoming(Authentication authentication) {
        return ResponseEntity.ok(assignmentService.getUpcoming(authentication.getName()));
    }
}
