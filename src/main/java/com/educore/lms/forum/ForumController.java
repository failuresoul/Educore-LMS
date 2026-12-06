package com.educore.lms.forum;

import jakarta.validation.Valid;
import java.net.URI;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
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
public class ForumController {

    private final ForumService forumService;

    @GetMapping("/courses/{courseId:[0-9]+}/threads")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<Page<ThreadSummaryResponse>> getCourseThreads(
            @PathVariable Long courseId,
            @RequestParam(defaultValue = "false") boolean unresolved,
            @RequestParam(required = false) String search,
            @PageableDefault(size = 20) Pageable pageable,
            Authentication authentication
    ) {
        return ResponseEntity.ok(
                forumService.getCourseThreads(courseId, unresolved, search, pageable, authentication.getName()));
    }

    @PostMapping("/courses/{courseId:[0-9]+}/threads")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ThreadDetailResponse> createThread(
            @PathVariable Long courseId,
            @Valid @RequestBody ThreadRequest request,
            Authentication authentication
    ) {
        ThreadDetailResponse response = forumService.createThread(courseId, request, authentication.getName());
        return ResponseEntity.created(URI.create("/api/threads/" + response.id())).body(response);
    }

    @GetMapping("/threads/{id:[0-9]+}")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ThreadDetailResponse> getThread(@PathVariable Long id, Authentication authentication) {
        return ResponseEntity.ok(forumService.getThread(id, authentication.getName()));
    }

    @PutMapping("/threads/{id:[0-9]+}")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ThreadDetailResponse> updateThread(
            @PathVariable Long id,
            @Valid @RequestBody ThreadRequest request,
            Authentication authentication
    ) {
        return ResponseEntity.ok(forumService.updateThread(id, request, authentication.getName()));
    }

    @DeleteMapping("/threads/{id:[0-9]+}")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<Void> deleteThread(@PathVariable Long id, Authentication authentication) {
        forumService.deleteThread(id, authentication.getName());
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/threads/{id:[0-9]+}/lock")
    @PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
    public ResponseEntity<ThreadDetailResponse> lockThread(
            @PathVariable Long id,
            @RequestParam(required = false) Boolean locked,
            Authentication authentication
    ) {
        return ResponseEntity.ok(forumService.lockThread(id, locked, authentication.getName()));
    }

    @PostMapping("/threads/{id:[0-9]+}/posts")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<PostResponse> addPost(
            @PathVariable Long id,
            @Valid @RequestBody PostRequest request,
            Authentication authentication
    ) {
        PostResponse response = forumService.addPost(id, request, authentication.getName());
        return ResponseEntity.created(URI.create("/api/posts/" + response.id())).body(response);
    }

    @PutMapping("/posts/{id:[0-9]+}")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<PostResponse> updatePost(
            @PathVariable Long id,
            @Valid @RequestBody PostRequest request,
            Authentication authentication
    ) {
        return ResponseEntity.ok(forumService.updatePost(id, request, authentication.getName()));
    }

    @DeleteMapping("/posts/{id:[0-9]+}")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<Void> deletePost(@PathVariable Long id, Authentication authentication) {
        forumService.deletePost(id, authentication.getName());
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/posts/{id:[0-9]+}/accept")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<PostResponse> acceptPost(@PathVariable Long id, Authentication authentication) {
        return ResponseEntity.ok(forumService.acceptPost(id, authentication.getName()));
    }
}
