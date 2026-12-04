package com.educore.lms.material;

import com.educore.lms.common.exception.BadRequestException;
import com.educore.lms.common.exception.ResourceNotFoundException;
import com.educore.lms.course.CourseModule;
import com.educore.lms.course.CourseModuleRepository;
import com.educore.lms.storage.StorageService;
import com.educore.lms.storage.StoredFile;
import com.educore.lms.user.User;
import com.educore.lms.user.UserRepository;
import java.util.List;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

/**
 * Real subject implementing {@link MaterialService} operations using {@link StorageService}.
 */
@Service
@RequiredArgsConstructor
public class RealMaterialService implements MaterialService {

    private final MaterialRepository materialRepository;
    private final CourseModuleRepository courseModuleRepository;
    private final UserRepository userRepository;
    private final StorageService storageService;
    private final MaterialMapper materialMapper;

    @Override
    @Transactional(readOnly = true)
    public List<MaterialResponse> list(Long moduleId, String currentUserEmail) {
        if (!courseModuleRepository.existsById(moduleId)) {
            throw new ResourceNotFoundException("Module not found with id: " + moduleId);
        }
        return materialRepository.findByModuleIdOrderByCreatedAtAsc(moduleId).stream()
                .map(materialMapper::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public MaterialResponse get(Long materialId, String currentUserEmail) {
        Material material = findMaterialById(materialId);
        return materialMapper.toResponse(material);
    }

    @Override
    @Transactional
    public MaterialResponse upload(
            Long moduleId,
            MultipartFile file,
            String title,
            String description,
            String externalUrl,
            String currentUserEmail
    ) {
        if (!StringUtils.hasText(title)) {
            throw new BadRequestException("Material title must not be blank");
        }

        CourseModule module = courseModuleRepository.findById(moduleId)
                .orElseThrow(() -> new ResourceNotFoundException("Module not found with id: " + moduleId));
        User uploader = userRepository.findByEmail(currentUserEmail)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with email: " + currentUserEmail));

        Material.MaterialBuilder builder = Material.builder()
                .title(title.trim())
                .description(description)
                .module(module)
                .uploadedBy(uploader);

        if (file != null && !file.isEmpty()) {
            String folder = "courses/" + module.getCourse().getId() + "/modules/" + moduleId;
            StoredFile stored = storageService.store(file, folder);
            String extension = extractExtension(stored.originalName());

            builder.type(MaterialType.FILE)
                    .storageKey(stored.storageKey())
                    .originalFileName(stored.originalName())
                    .contentType(stored.contentType())
                    .sizeBytes(stored.size())
                    .fileExtension(extension);
        } else if (StringUtils.hasText(externalUrl)) {
            builder.type(MaterialType.LINK)
                    .externalUrl(externalUrl.trim())
                    .fileExtension("link")
                    .sizeBytes(0L);
        } else {
            throw new BadRequestException("Either a file or an external URL must be provided");
        }

        Material saved = materialRepository.save(builder.build());
        return materialMapper.toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public MaterialDownload download(Long materialId, String currentUserEmail) {
        Material material = findMaterialById(materialId);
        if (material.getType() == MaterialType.LINK || !StringUtils.hasText(material.getStorageKey())) {
            throw new BadRequestException("External link materials cannot be downloaded as files");
        }

        Resource resource = storageService.load(material.getStorageKey());
        String filename = StringUtils.hasText(material.getOriginalFileName())
                ? material.getOriginalFileName()
                : "material-" + material.getId();
        String contentType = StringUtils.hasText(material.getContentType())
                ? material.getContentType()
                : "application/octet-stream";

        return new MaterialDownload(resource, filename, contentType);
    }

    @Override
    @Transactional
    public void delete(Long materialId, String currentUserEmail) {
        Material material = findMaterialById(materialId);
        if (material.getType() == MaterialType.FILE && StringUtils.hasText(material.getStorageKey())) {
            storageService.delete(material.getStorageKey());
        }
        materialRepository.delete(material);
    }

    private Material findMaterialById(Long materialId) {
        return materialRepository.findById(materialId)
                .orElseThrow(() -> new ResourceNotFoundException("Material not found with id: " + materialId));
    }

    private String extractExtension(String filename) {
        if (!StringUtils.hasText(filename)) {
            return "unknown";
        }
        int lastDot = filename.lastIndexOf('.');
        if (lastDot < 0 || lastDot == filename.length() - 1) {
            return "unknown";
        }
        return filename.substring(lastDot + 1).toLowerCase(Locale.ROOT);
    }
}
