package com.educore.lms.storage;

import com.cloudinary.Cloudinary;
import com.cloudinary.api.exceptions.NotFound;
import com.cloudinary.utils.ObjectUtils;
import com.educore.lms.common.exception.FileStorageException;
import com.educore.lms.common.exception.ResourceNotFoundException;
import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.MalformedURLException;
import java.net.URI;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.web.multipart.MultipartFile;
import lombok.extern.slf4j.Slf4j;

/**
 * Design Pattern: Adapter - converts the Cloudinary Java SDK (Uploader and Url APIs) to our StorageService interface.
 */
@Slf4j
public class CloudinaryStorageAdapter implements StorageService {

    private static final List<String> DELIVERY_TYPES = List.of("image", "raw", "video");

    private final Cloudinary cloudinary;

    public CloudinaryStorageAdapter(Cloudinary cloudinary) {
        this.cloudinary = cloudinary;
    }

    @Override
    public StoredFile store(MultipartFile file, String folder) {
        String originalName = StorageValidationUtils.validateAndExtractOriginalName(file);
        String cleanFolder = StorageValidationUtils.sanitizeFolder(folder);
        String generatedPublicId = UUID.randomUUID().toString();

        Map<String, Object> options = new HashMap<>();
        options.put("resource_type", "auto");
        options.put("public_id", generatedPublicId);
        if (!cleanFolder.isEmpty()) {
            options.put("folder", cleanFolder);
        }

        try {
            Map<?, ?> uploadResult = cloudinary.uploader().upload(file.getBytes(), options);
            String defaultKey = cleanFolder.isEmpty()
                    ? generatedPublicId
                    : cleanFolder + "/" + generatedPublicId;

            String storageKey = extractString(uploadResult, "public_id", defaultKey);
            String url = extractString(uploadResult, "secure_url", null);
            if (url == null) {
                url = extractString(uploadResult, "url", null);
            }
            if (url == null) {
                url = publicUrl(storageKey);
            }

            String contentType = file.getContentType() != null
                    ? file.getContentType()
                    : "application/octet-stream";

            return new StoredFile(
                    storageKey,
                    originalName,
                    contentType,
                    file.getSize(),
                    url
            );
        } catch (IOException ex) {
            throw new FileStorageException("Failed to upload file to Cloudinary: " + originalName, ex);
        }
    }

    /**
     * Uploads use resource_type "auto", so Cloudinary files the asset as image, video or raw depending on
     * its content (PDF and images are "image", DOCX/ZIP/TXT are "raw", MP4 is "video"). The storage key does
     * not record which one was chosen, so try each delivery type until the asset is found.
     */
    @Override
    public Resource load(String storageKey) {
        String normalizedKey = StorageValidationUtils.validateStorageKey(storageKey);
        for (String resourceType : DELIVERY_TYPES) {
            String url = cloudinary.url().secure(true).resourceType(resourceType).generate(normalizedKey);
            if (isDeliverable(url)) {
                return toResource(url, storageKey);
            }
        }

        // Public delivery failed. Free Cloudinary accounts block public delivery of PDF and ZIP files
        // (HTTP 401) unless "Allow delivery of PDF and ZIP files" is enabled, so fall back to a signed,
        // API-authenticated download URL, which is not subject to that restriction.
        Resource signed = signedDownload(normalizedKey);
        if (signed != null) {
            return signed;
        }
        throw new ResourceNotFoundException("File not found in Cloudinary for storage key: " + storageKey);
    }

    /** Strict check: only an HTTP 200 counts (UrlResource.exists() can treat a 401 error page as present). */
    boolean isDeliverable(String url) {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) URI.create(url).toURL().openConnection();
            connection.setRequestMethod("HEAD");
            connection.setConnectTimeout(5000);
            connection.setReadTimeout(10000);
            connection.setInstanceFollowRedirects(true);
            return connection.getResponseCode() == HttpURLConnection.HTTP_OK;
        } catch (IOException | IllegalArgumentException ex) {
            return false;
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private Resource signedDownload(String normalizedKey) {
        for (String resourceType : DELIVERY_TYPES) {
            try {
                Map<?, ?> info = cloudinary.api().resource(normalizedKey, ObjectUtils.asMap("resource_type", resourceType));
                Object format = info != null ? info.get("format") : null;
                String url = cloudinary.privateDownload(
                        normalizedKey,
                        format != null ? format.toString() : "",
                        ObjectUtils.asMap("resource_type", resourceType, "type", "upload")
                );
                return toResource(url, normalizedKey);
            } catch (NotFound ex) {
                // not stored under this resource type; try the next one
            } catch (Exception ex) {
                log.warn("Cloudinary signed download failed for key {} as {}: {}", normalizedKey, resourceType, ex.getMessage());
            }
        }
        return null;
    }

    private Resource toResource(String url, String storageKey) {
        try {
            return new UrlResource(url);
        } catch (MalformedURLException ex) {
            throw new FileStorageException("Invalid Cloudinary URL for storage key: " + storageKey, ex);
        }
    }

    @Override
    public void delete(String storageKey) {
        String normalizedKey = StorageValidationUtils.validateStorageKey(storageKey);
        try {
            cloudinary.uploader().destroy(normalizedKey, ObjectUtils.emptyMap());
        } catch (IOException ex) {
            throw new FileStorageException("Failed to delete file from Cloudinary: " + storageKey, ex);
        }
    }

    @Override
    public String publicUrl(String storageKey) {
        String normalizedKey = StorageValidationUtils.validateStorageKey(storageKey);
        return cloudinary.url().secure(true).generate(normalizedKey);
    }

    private String extractString(Map<?, ?> map, String key, String fallback) {
        if (map == null) {
            return fallback;
        }
        Object value = map.get(key);
        return value != null ? value.toString() : fallback;
    }
}
