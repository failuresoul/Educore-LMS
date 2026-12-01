package com.educore.lms.storage;

import com.educore.lms.common.exception.BadRequestException;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.util.Locale;
import java.util.Set;

/**
 * Shared validation and path-sanitisation helper for {@link StorageService} adapters.
 */
final class StorageFileValidator {

    static final long MAX_FILE_SIZE_BYTES = 20L * 1024 * 1024;

    static final Set<String> ALLOWED_EXTENSIONS = Set.of(
            "pdf", "docx", "pptx", "xlsx", "zip", "png", "jpg", "mp4", "txt"
    );

    private StorageFileValidator() {
    }

    /**
     * Validates size, path safety, and extension of the uploaded file, returning a sanitised filename.
     */
    static String validateAndSanitizeFilename(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("File must not be empty");
        }
        if (file.getSize() > MAX_FILE_SIZE_BYTES) {
            throw new BadRequestException("File size exceeds maximum allowed limit of 20 MB");
        }

        String rawFilename = file.getOriginalFilename();
        if (!StringUtils.hasText(rawFilename)) {
            throw new BadRequestException("Original filename must not be blank");
        }
        rejectPathTraversal(rawFilename, "filename");

        String baseName = extractBaseFilename(rawFilename);
        String extension = extractExtension(baseName);
        if (!ALLOWED_EXTENSIONS.contains(extension)) {
            throw new BadRequestException("File extension '" + extension + "' is not allowed");
        }

        return baseName.replaceAll("[^a-zA-Z0-9._-]", "_");
    }

    /**
     * Sanitises an optional folder name and rejects any path traversal attempts.
     */
    static String sanitizeFolder(String folder) {
        if (!StringUtils.hasText(folder)) {
            return "";
        }
        rejectPathTraversal(folder, "folder");

        String normalized = folder.replace('\\', '/').replaceAll("^/+|/+$", "");
        if (normalized.isEmpty()) {
            return "";
        }
        String[] segments = normalized.split("/");
        StringBuilder result = new StringBuilder();
        for (String segment : segments) {
            if (!StringUtils.hasText(segment)) {
                continue;
            }
            String cleanSegment = segment.replaceAll("[^a-zA-Z0-9._-]", "_");
            if (!result.isEmpty()) {
                result.append('/');
            }
            result.append(cleanSegment);
        }
        return result.toString();
    }

    /**
     * Validates a storage key against blank values and path traversal sequences.
     */
    static String validateStorageKey(String storageKey) {
        if (!StringUtils.hasText(storageKey)) {
            throw new BadRequestException("Storage key must not be blank");
        }
        rejectPathTraversal(storageKey, "storage key");
        return storageKey.replace('\\', '/').replaceAll("^/+", "");
    }

    static String extractExtension(String filename) {
        int lastDot = filename.lastIndexOf('.');
        if (lastDot <= 0 || lastDot == filename.length() - 1) {
            throw new BadRequestException("File must have a valid extension");
        }
        return filename.substring(lastDot + 1).toLowerCase(Locale.ROOT);
    }

    private static String extractBaseFilename(String rawFilename) {
        String normalized = rawFilename.replace('\\', '/');
        int lastSlash = normalized.lastIndexOf('/');
        String baseName = lastSlash >= 0 ? normalized.substring(lastSlash + 1) : normalized;
        if (!StringUtils.hasText(baseName)) {
            throw new BadRequestException("Original filename must not be blank");
        }
        return baseName;
    }

    private static void rejectPathTraversal(String value, String label) {
        if (value.contains("..")) {
            throw new BadRequestException("Invalid " + label + ": path traversal ('..') is not allowed");
        }
    }
}
