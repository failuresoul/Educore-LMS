package com.educore.lms.storage;

import com.educore.lms.common.exception.BadRequestException;
import com.educore.lms.common.exception.FileStorageException;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.net.MalformedURLException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.UUID;

/** Design Pattern: Adapter - converts java.nio.file.Files API to our StorageService interface. */
public class LocalFileStorageAdapter implements StorageService {

    private final Path rootLocation;

    public LocalFileStorageAdapter(String localDir) {
        this.rootLocation = Paths.get(localDir).toAbsolutePath().normalize();
        try {
            Files.createDirectories(this.rootLocation);
        } catch (IOException ex) {
            throw new FileStorageException("Could not initialize local storage directory: " + this.rootLocation, ex);
        }
    }

    @Override
    public StoredFile store(MultipartFile file, String folder) {
        String sanitizedFilename = StorageFileValidator.validateAndSanitizeFilename(file);
        String sanitizedFolder = StorageFileValidator.sanitizeFolder(folder);

        String uniqueFilename = UUID.randomUUID() + "_" + sanitizedFilename;
        String storageKey = sanitizedFolder.isEmpty()
                ? uniqueFilename
                : sanitizedFolder + "/" + uniqueFilename;

        Path targetPath = resolveSafePath(storageKey);
        try {
            Files.createDirectories(targetPath.getParent());
            try (InputStream inputStream = file.getInputStream()) {
                Files.copy(inputStream, targetPath, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException ex) {
            throw new FileStorageException("Failed to store file locally: " + sanitizedFilename, ex);
        }

        return new StoredFile(
                storageKey,
                file.getOriginalFilename(),
                file.getContentType(),
                file.getSize(),
                publicUrl(storageKey)
        );
    }

    @Override
    public Resource load(String storageKey) {
        Path targetPath = resolveSafePath(storageKey);
        try {
            Resource resource = new UrlResource(targetPath.toUri());
            if (!resource.exists() || !resource.isReadable()) {
                throw new FileStorageException("File not found or not readable: " + storageKey);
            }
            return resource;
        } catch (MalformedURLException ex) {
            throw new FileStorageException("Could not load file: " + storageKey, ex);
        }
    }

    @Override
    public void delete(String storageKey) {
        Path targetPath = resolveSafePath(storageKey);
        try {
            Files.deleteIfExists(targetPath);
        } catch (IOException ex) {
            throw new FileStorageException("Failed to delete local file: " + storageKey, ex);
        }
    }

    @Override
    public String publicUrl(String storageKey) {
        String validKey = StorageFileValidator.validateStorageKey(storageKey);
        return "/uploads/" + validKey;
    }

    private Path resolveSafePath(String storageKey) {
        String validKey = StorageFileValidator.validateStorageKey(storageKey);
        Path resolved = rootLocation.resolve(validKey).normalize();
        if (!resolved.startsWith(rootLocation)) {
            throw new BadRequestException("Invalid storage key: path traversal is not allowed");
        }
        return resolved;
    }
}
