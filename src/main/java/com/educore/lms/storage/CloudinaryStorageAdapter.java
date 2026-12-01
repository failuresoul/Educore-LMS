package com.educore.lms.storage;

import com.cloudinary.Cloudinary;
import com.cloudinary.utils.ObjectUtils;
import com.educore.lms.common.exception.FileStorageException;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.net.MalformedURLException;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Design Pattern: Adapter - converts Cloudinary Java SDK to our StorageService interface. */
public class CloudinaryStorageAdapter implements StorageService {

    private final Cloudinary cloudinary;

    public CloudinaryStorageAdapter(Cloudinary cloudinary) {
        this.cloudinary = cloudinary;
    }

    @Override
    public StoredFile store(MultipartFile file, String folder) {
        String sanitizedFilename = StorageFileValidator.validateAndSanitizeFilename(file);
        String sanitizedFolder = StorageFileValidator.sanitizeFolder(folder);
        String publicId = UUID.randomUUID().toString();

        Map<String, Object> options = new HashMap<>();
        options.put("resource_type", "auto");
        options.put("public_id", publicId);
        if (!sanitizedFolder.isEmpty()) {
            options.put("folder", sanitizedFolder);
        }

        try {
            Map<?, ?> uploadResult = cloudinary.uploader().upload(file.getBytes(), options);
            String fallbackKey = sanitizedFolder.isEmpty() ? publicId : sanitizedFolder + "/" + publicId;
            String storageKey = uploadResult.get("public_id") != null
                    ? String.valueOf(uploadResult.get("public_id"))
                    : fallbackKey;
            String url = extractUrl(uploadResult, storageKey);

            return new StoredFile(
                    storageKey,
                    file.getOriginalFilename(),
                    file.getContentType(),
                    file.getSize(),
                    url
            );
        } catch (IOException ex) {
            throw new FileStorageException("Failed to upload file to Cloudinary: " + sanitizedFilename, ex);
        }
    }

    @Override
    public Resource load(String storageKey) {
        String validKey = StorageFileValidator.validateStorageKey(storageKey);
        try {
            return new UrlResource(publicUrl(validKey));
        } catch (MalformedURLException ex) {
            throw new FileStorageException("Invalid Cloudinary URL for storage key: " + validKey, ex);
        }
    }

    @Override
    public void delete(String storageKey) {
        String validKey = StorageFileValidator.validateStorageKey(storageKey);
        try {
            cloudinary.uploader().destroy(validKey, ObjectUtils.emptyMap());
        } catch (IOException ex) {
            throw new FileStorageException("Failed to delete file from Cloudinary: " + validKey, ex);
        }
    }

    @Override
    public String publicUrl(String storageKey) {
        String validKey = StorageFileValidator.validateStorageKey(storageKey);
        return cloudinary.url().secure(true).generate(validKey);
    }

    private String extractUrl(Map<?, ?> uploadResult, String storageKey) {
        if (uploadResult.get("secure_url") != null) {
            return String.valueOf(uploadResult.get("secure_url"));
        }
        if (uploadResult.get("url") != null) {
            return String.valueOf(uploadResult.get("url"));
        }
        return publicUrl(storageKey);
    }
}
