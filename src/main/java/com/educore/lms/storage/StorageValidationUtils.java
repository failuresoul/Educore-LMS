package com.educore.lms.storage;

import com.educore.lms.common.exception.BadRequestException;
import java.util.Locale;
import java.util.Set;
import org.springframework.web.multipart.MultipartFile;

final class StorageValidationUtils {

    static final long MAX_FILE_SIZE_BYTES = 20L * 1024 * 1024;
    static final Set<String> ALLOWED_EXTENSIONS = Set.of(
            "pdf", "docx", "pptx", "xlsx", "zip", "png", "jpg", "mp4", "txt"
    );

    private StorageValidationUtils() {
    }

    static String validateAndExtractOriginalName(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("File must not be empty");
        }
        if (file.getSize() > MAX_FILE_SIZE_BYTES) {
            throw new BadRequestException("File size exceeds maximum allowed limit of 20 MB");
        }

        String rawName = file.getOriginalFilename();
        if (rawName == null || rawName.isBlank()) {
            throw new BadRequestException("Filename must not be empty");
        }
        if (rawName.contains("..") || rawName.contains("\0")) {
            throw new BadRequestException("Invalid filename: path traversal is not allowed");
        }

        String baseName = extractBaseName(rawName);
        if (baseName.isBlank()) {
            throw new BadRequestException("Filename must not be empty");
        }

        String extension = extractExtension(baseName);
        if (extension.isEmpty() || !ALLOWED_EXTENSIONS.contains(extension)) {
            throw new BadRequestException(
                    "File extension '." + extension + "' is not allowed. Allowed extensions: " + ALLOWED_EXTENSIONS
            );
        }

        return baseName;
    }

    static String sanitizeFilename(String baseName) {
        String sanitized = baseName.replaceAll("[^a-zA-Z0-9._-]", "_");
        if (sanitized.isBlank() || sanitized.equals(".") || sanitized.equals("..")) {
            throw new BadRequestException("Invalid filename");
        }
        return sanitized;
    }

    static String sanitizeFolder(String folder) {
        if (folder == null || folder.isBlank()) {
            return "";
        }
        if (folder.contains("..") || folder.contains("\0") || folder.contains(":")) {
            throw new BadRequestException("Invalid folder path: path traversal is not allowed");
        }

        String normalized = folder.replace('\\', '/').replaceAll("^/+|/+$", "");
        if (normalized.isEmpty()) {
            return "";
        }

        String[] segments = normalized.split("/");
        StringBuilder cleaned = new StringBuilder();
        for (String segment : segments) {
            if (segment.isBlank() || segment.equals(".") || segment.equals("..")) {
                throw new BadRequestException("Invalid folder path segment: " + segment);
            }
            String safeSegment = segment.replaceAll("[^a-zA-Z0-9_-]", "_");
            if (!cleaned.isEmpty()) {
                cleaned.append('/');
            }
            cleaned.append(safeSegment);
        }
        return cleaned.toString();
    }

    static String validateStorageKey(String storageKey) {
        if (storageKey == null || storageKey.isBlank()) {
            throw new BadRequestException("Storage key must not be empty");
        }
        if (storageKey.contains("..") || storageKey.contains("\0") || storageKey.contains(":")) {
            throw new BadRequestException("Invalid storage key: path traversal is not allowed");
        }
        if (storageKey.startsWith("/") || storageKey.startsWith("\\")) {
            throw new BadRequestException("Invalid storage key: absolute paths are not allowed");
        }
        return storageKey.replace('\\', '/');
    }

    private static String extractBaseName(String rawName) {
        int lastForwardSlash = rawName.lastIndexOf('/');
        int lastBackSlash = rawName.lastIndexOf('\\');
        int lastSeparator = Math.max(lastForwardSlash, lastBackSlash);
        return lastSeparator >= 0 ? rawName.substring(lastSeparator + 1) : rawName;
    }

    private static String extractExtension(String filename) {
        int lastDot = filename.lastIndexOf('.');
        if (lastDot < 0 || lastDot == filename.length() - 1) {
            return "";
        }
        return filename.substring(lastDot + 1).toLowerCase(Locale.ROOT);
    }
}
