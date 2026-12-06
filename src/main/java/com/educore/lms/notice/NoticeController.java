package com.educore.lms.notice;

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
public class NoticeController {

    private final NoticeService noticeService;

    @GetMapping("/notices")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<List<NoticeResponse>> getMyNotices(Authentication authentication) {
        return ResponseEntity.ok(noticeService.getMyNotices(authentication.getName()));
    }

    @GetMapping("/notices/archived")
    @PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
    public ResponseEntity<List<NoticeResponse>> getArchivedNotices(Authentication authentication) {
        return ResponseEntity.ok(noticeService.getArchivedNotices(authentication.getName()));
    }

    @GetMapping("/courses/{courseId:[0-9]+}/notices")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<List<NoticeResponse>> getCourseNotices(
            @PathVariable Long courseId,
            Authentication authentication
    ) {
        return ResponseEntity.ok(noticeService.getCourseNotices(courseId, authentication.getName()));
    }

    @GetMapping("/notices/{id:[0-9]+}")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<NoticeResponse> getNoticeById(
            @PathVariable Long id,
            Authentication authentication
    ) {
        return ResponseEntity.ok(noticeService.getNoticeById(id, authentication.getName()));
    }

    @PostMapping("/notices")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<NoticeResponse> createGlobalNotice(
            @Valid @RequestBody NoticeRequest request,
            Authentication authentication
    ) {
        NoticeResponse response = noticeService.createGlobalNotice(request, authentication.getName());
        URI location = URI.create("/api/notices/" + response.id());
        return ResponseEntity.created(location).body(response);
    }

    @PostMapping("/courses/{courseId:[0-9]+}/notices")
    @PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
    public ResponseEntity<NoticeResponse> createCourseNotice(
            @PathVariable Long courseId,
            @Valid @RequestBody NoticeRequest request,
            Authentication authentication
    ) {
        NoticeResponse response = noticeService.createCourseNotice(courseId, request, authentication.getName());
        URI location = URI.create("/api/notices/" + response.id());
        return ResponseEntity.created(location).body(response);
    }

    @PutMapping("/notices/{id:[0-9]+}")
    @PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
    public ResponseEntity<NoticeResponse> updateNotice(
            @PathVariable Long id,
            @Valid @RequestBody NoticeRequest request,
            Authentication authentication
    ) {
        return ResponseEntity.ok(noticeService.updateNotice(id, request, authentication.getName()));
    }

    @DeleteMapping("/notices/{id:[0-9]+}")
    @PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
    public ResponseEntity<Void> deleteNotice(
            @PathVariable Long id,
            Authentication authentication
    ) {
        noticeService.deleteNotice(id, authentication.getName());
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/notices/{id:[0-9]+}/pin")
    @PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
    public ResponseEntity<NoticeResponse> togglePin(
            @PathVariable Long id,
            @RequestParam(required = false) Boolean pinned,
            Authentication authentication
    ) {
        return ResponseEntity.ok(noticeService.togglePin(id, pinned, authentication.getName()));
    }
}
