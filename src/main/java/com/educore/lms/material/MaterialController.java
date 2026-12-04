package com.educore.lms.material;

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
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class MaterialController {

    private final MaterialService materialService;

    @GetMapping("/modules/{moduleId}/materials")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<List<MaterialResponse>> listMaterials(
            @PathVariable Long moduleId,
            Authentication authentication
    ) {
        return ResponseEntity.ok(materialService.list(moduleId, authentication.getName()));
    }

    @PostMapping(value = "/modules/{moduleId}/materials", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
    public ResponseEntity<MaterialResponse> uploadMaterial(
            @PathVariable Long moduleId,
            @RequestPart(value = "file", required = false) MultipartFile file,
            @RequestParam String title,
            @RequestParam(required = false) String description,
            @RequestParam(required = false) String externalUrl,
            Authentication authentication
    ) {
        MaterialResponse response = materialService.upload(
                moduleId, file, title, description, externalUrl, authentication.getName());
        URI location = URI.create("/api/materials/" + response.id());
        return ResponseEntity.created(location).body(response);
    }

    @GetMapping("/materials/{id}")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<MaterialResponse> getMaterial(
            @PathVariable Long id,
            Authentication authentication
    ) {
        return ResponseEntity.ok(materialService.get(id, authentication.getName()));
    }

    @GetMapping("/materials/{id}/download")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<Resource> downloadMaterial(
            @PathVariable Long id,
            Authentication authentication
    ) {
        MaterialDownload download = materialService.download(id, authentication.getName());
        MediaType mediaType = MediaType.parseMediaType(download.contentType());
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename(download.filename())
                .build();

        return ResponseEntity.ok()
                .contentType(mediaType)
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .body(download.resource());
    }

    @DeleteMapping("/materials/{id}")
    @PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
    public ResponseEntity<Void> deleteMaterial(
            @PathVariable Long id,
            Authentication authentication
    ) {
        materialService.delete(id, authentication.getName());
        return ResponseEntity.noContent().build();
    }
}
