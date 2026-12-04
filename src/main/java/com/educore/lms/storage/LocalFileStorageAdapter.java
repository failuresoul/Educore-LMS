package com.educore.lms.storage;

import com.educore.lms.common.exception.BadRequestException;
import com.educore.lms.common.exception.FileStorageException;
import com.educore.lms.common.exception.ResourceNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.net.MalformedURLException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.UUID;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.web.multipart.MultipartFile;

/**
 * Design Pattern: Adapter - converts the Java NIO Files API (java.nio.file.Files) to our StorageService interface.
 */
public class LocalFileStorageAdapter implements StorageService {

    private final Path rootLocation;

    public LocalFileStorageAdapter(String localDir) {
        String resolvedDir = (localDir == null || localDir.isBlank()) ? "./uploads" : localDir;
        this.rootLocation = Paths.get(resolvedDir).toAbsolutePath().normalize();
        try {
            Files.createDirectories(this.rootLocation);
        } catch (IOException ex) {
            throw new FileStorageException("Could not initialize local storage directory: " + this.rootLocation, ex);
        }
    }

    @Override
    public StoredFile store(MultipartFile file, String folder) {
        String originalName = StorageValidationUtils.validateAndExtractOriginalName(file);
        String sanitizedName = StorageValidationUtils.sanitizeFilename(originalName);
        String cleanFolder = StorageValidationUtils.sanitizeFolder(folder);

        String storedFilename = UUID.randomUUID() + "_" + sanitizedName;
        String storageKey = cleanFolder.isEmpty() ? storedFilename : cleanFolder + "/" + storedFilename;

        Path targetDir = cleanFolder.isEmpty()
                ? rootLocation
                : rootLocation.resolve(cleanFolder).normalize();
        ensureInsideRoot(targetDir);

        Path targetFile = targetDir.resolve(storedFilename).normalize();
        ensureInsideRoot(targetFile);

        try {
            Files.createDirectories(targetDir);
            try (InputStream inputStream = file.getInputStream()) {
                Files.copy(inputStream, targetFile, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException ex) {
            throw new FileStorageException("Failed to store file locally: " + originalName, ex);
        }

        String contentType = file.getContentType() != null
                ? file.getContentType()
                : "application/octet-stream";

        return new StoredFile(
                storageKey,
                originalName,
                contentType,
                file.getSize(),
                publicUrl(storageKey)
        );
    }

    @Override
    public Resource load(String storageKey) {
        Path filePath = resolveSafePath(storageKey);
        if (!Files.exists(filePath) || !Files.isRegularFile(filePath)) {
            throw new ResourceNotFoundException("File not found with storage key: " + storageKey);
        }

        try {
            Resource resource = new UrlResource(filePath.toUri());
            if (!resource.exists() || !resource.isReadable()) {
                throw new FileStorageException("Could not read file with storage key: " + storageKey);
            }
            return resource;
        } catch (MalformedURLException ex) {
            throw new FileStorageException("Invalid file URI for storage key: " + storageKey, ex);
        }
    }

    @Override
    public void delete(String storageKey) {
        Path filePath = resolveSafePath(storageKey);
        try {
            Files.deleteIfExists(filePath);
        } catch (IOException ex) {
            throw new FileStorageException("Failed to delete file with storage key: " + storageKey, ex);
        }
    }

    @Override
    public String publicUrl(String storageKey) {
        String normalizedKey = StorageValidationUtils.validateStorageKey(storageKey);
        return "/uploads/" + normalizedKey;
    }

    private Path resolveSafePath(String storageKey) {
        String normalizedKey = StorageValidationUtils.validateStorageKey(storageKey);
        Path resolved = rootLocation.resolve(normalizedKey).normalize();
        ensureInsideRoot(resolved);
        return resolved;
    }

    private void ensureInsideRoot(Path target) {
        if (!target.startsWith(rootLocation)) {
            throw new BadRequestException("Invalid storage path: escapes configured root directory");
        }
    }
}
