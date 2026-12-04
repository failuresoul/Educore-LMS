package com.educore.lms.submission;

import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class SubmissionController {

    private final SubmissionService submissionService;

    @PostMapping(value = "/assignments/{id:[0-9]+}/submissions", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<SubmissionResponse> submit(
            @PathVariable Long id,
            @RequestPart("file") MultipartFile file,
            Authentication authentication
    ) {
        SubmissionResponse response = submissionService.submit(id, file, authentication.getName());
        URI location = URI.create("/api/submissions/" + response.id());
        return ResponseEntity.created(location).body(response);
    }

    @GetMapping("/assignments/{id:[0-9]+}/submissions")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<List<SubmissionResponse>> getSubmissionsForAssignment(
            @PathVariable Long id,
            Authentication authentication
    ) {
        return ResponseEntity.ok(submissionService.getSubmissionsForAssignment(id, authentication.getName()));
    }

    @GetMapping("/submissions/{id:[0-9]+}/download")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<Resource> downloadSubmission(
            @PathVariable Long id,
            Authentication authentication
    ) {
        SubmissionDownload download = submissionService.downloadSubmission(id, authentication.getName());
        MediaType mediaType = MediaType.parseMediaType(download.contentType());
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename(download.filename())
                .build();

        return ResponseEntity.ok()
                .contentType(mediaType)
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .body(download.resource());
    }

    @PatchMapping("/submissions/{id:[0-9]+}/grade")
    @PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
    public ResponseEntity<SubmissionResponse> gradeSubmission(
            @PathVariable Long id,
            @Valid @RequestBody GradeSubmissionRequest request,
            Authentication authentication
    ) {
        return ResponseEntity.ok(submissionService.gradeSubmission(id, request, authentication.getName()));
    }

    @GetMapping("/submissions/pending")
    @PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
    public ResponseEntity<List<SubmissionResponse>> getPendingSubmissions(Authentication authentication) {
        return ResponseEntity.ok(submissionService.getPendingSubmissions(authentication.getName()));
    }
}
