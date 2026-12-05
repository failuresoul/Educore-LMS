package com.educore.lms.course;

import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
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
@RequestMapping("/api/courses")
@RequiredArgsConstructor
public class CourseController {

    private final CourseService courseService;

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<Page<CourseResponse>> getPublishedCourses(
            @RequestParam(required = false) String search,
            @PageableDefault(size = 10) Pageable pageable
    ) {
        return ResponseEntity.ok(courseService.getPublishedCourses(search, pageable));
    }

    @GetMapping("/my")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<List<CourseResponse>> getMyCourses(Authentication authentication) {
        return ResponseEntity.ok(courseService.getMyCourses(authentication.getName()));
    }

    @GetMapping("/{id:[0-9]+}")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<CourseResponse> getCourseById(
            @PathVariable Long id,
            Authentication authentication
    ) {
        return ResponseEntity.ok(courseService.getCourseById(id, authentication.getName()));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
    public ResponseEntity<CourseResponse> createCourse(
            @Valid @RequestBody CourseRequest request,
            Authentication authentication
    ) {
        CourseResponse response = courseService.createCourse(request, authentication.getName());
        URI location = URI.create("/api/courses/" + response.id());
        return ResponseEntity.created(location).body(response);
    }

    @PutMapping("/{id:[0-9]+}")
    @PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
    public ResponseEntity<CourseResponse> updateCourse(
            @PathVariable Long id,
            @Valid @RequestBody CourseRequest request,
            Authentication authentication
    ) {
        return ResponseEntity.ok(courseService.updateCourse(id, request, authentication.getName()));
    }

    @DeleteMapping("/{id:[0-9]+}")
    @PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
    public ResponseEntity<Void> deleteCourse(
            @PathVariable Long id,
            Authentication authentication
    ) {
        courseService.deleteCourse(id, authentication.getName());
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/{id:[0-9]+}/publish")
    @PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
    public ResponseEntity<CourseResponse> publishCourse(
            @PathVariable Long id,
            @RequestParam(required = false) Boolean published,
            Authentication authentication
    ) {
        return ResponseEntity.ok(courseService.publishCourse(id, published, authentication.getName()));
    }

    @GetMapping("/{courseId:[0-9]+}/modules")
    @PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
    public ResponseEntity<List<ModuleResponse>> getModules(
            @PathVariable Long courseId,
            Authentication authentication
    ) {
        return ResponseEntity.ok(courseService.getModules(courseId, authentication.getName()));
    }

    @PostMapping("/{courseId:[0-9]+}/modules")
    @PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
    public ResponseEntity<ModuleResponse> createModule(
            @PathVariable Long courseId,
            @Valid @RequestBody ModuleRequest request,
            Authentication authentication
    ) {
        ModuleResponse response = courseService.createModule(courseId, request, authentication.getName());
        URI location = URI.create("/api/courses/" + courseId + "/modules/" + response.id());
        return ResponseEntity.created(location).body(response);
    }

    @PutMapping("/{courseId:[0-9]+}/modules/{moduleId:[0-9]+}")
    @PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
    public ResponseEntity<ModuleResponse> updateModule(
            @PathVariable Long courseId,
            @PathVariable Long moduleId,
            @Valid @RequestBody ModuleRequest request,
            Authentication authentication
    ) {
        return ResponseEntity.ok(courseService.updateModule(courseId, moduleId, request, authentication.getName()));
    }

    @DeleteMapping("/{courseId:[0-9]+}/modules/{moduleId:[0-9]+}")
    @PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
    public ResponseEntity<Void> deleteModule(
            @PathVariable Long courseId,
            @PathVariable Long moduleId,
            Authentication authentication
    ) {
        courseService.deleteModule(courseId, moduleId, authentication.getName());
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/{courseId:[0-9]+}/modules/reorder")
    @PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
    public ResponseEntity<List<ModuleResponse>> reorderModules(
            @PathVariable Long courseId,
            @Valid @RequestBody ModuleReorderRequest request,
            Authentication authentication
    ) {
        return ResponseEntity.ok(courseService.reorderModules(courseId, request.moduleIds(), authentication.getName()));
    }
}
