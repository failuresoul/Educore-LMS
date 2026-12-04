package com.educore.lms.material;

import com.educore.lms.storage.StorageService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class MaterialMapper {

    private final FileTypeFlyweightFactory fileTypeFlyweightFactory;
    private final StorageService storageService;

    public MaterialResponse toResponse(Material material) {
        String extension = material.getType() == MaterialType.LINK
                ? "link"
                : material.getFileExtension();
        FileTypeInfo fileType = fileTypeFlyweightFactory.getFileTypeInfo(extension);

        String url = material.getType() == MaterialType.LINK
                ? material.getExternalUrl()
                : (material.getStorageKey() != null ? storageService.publicUrl(material.getStorageKey()) : null);

        Long moduleId = material.getModule() != null ? material.getModule().getId() : null;
        Long uploadedById = material.getUploadedBy() != null ? material.getUploadedBy().getId() : null;
        String uploadedByName = material.getUploadedBy() != null ? material.getUploadedBy().getFullName() : null;

        return new MaterialResponse(
                material.getId(),
                moduleId,
                material.getTitle(),
                material.getDescription(),
                material.getType(),
                material.getOriginalFileName(),
                material.getContentType(),
                material.getSizeBytes(),
                url,
                fileType,
                uploadedById,
                uploadedByName,
                material.getCreatedAt()
        );
    }
}
