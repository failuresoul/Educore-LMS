package com.educore.lms.material;

import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import org.springframework.stereotype.Component;

/** Design Pattern: Flyweight - caches and shares immutable FileTypeInfo instances by file extension. */
@Component
public class FileTypeFlyweightFactory {

    private static final String UNKNOWN_KEY = "unknown";

    private static final Map<String, FileTypeInfo> DEFINITIONS = Map.ofEntries(
            Map.entry("pdf", new FileTypeInfo("pdf", "PDF Document", "bi-file-earmark-pdf", true, "DOCUMENT")),
            Map.entry("docx", new FileTypeInfo("docx", "Word Document", "bi-file-earmark-word", false, "DOCUMENT")),
            Map.entry("pptx", new FileTypeInfo("pptx", "PowerPoint Presentation", "bi-file-earmark-ppt", false, "PRESENTATION")),
            Map.entry("xlsx", new FileTypeInfo("xlsx", "Excel Spreadsheet", "bi-file-earmark-excel", false, "SPREADSHEET")),
            Map.entry("zip", new FileTypeInfo("zip", "ZIP Archive", "bi-file-earmark-zip", false, "ARCHIVE")),
            Map.entry("png", new FileTypeInfo("png", "PNG Image", "bi-file-earmark-image", true, "IMAGE")),
            Map.entry("jpg", new FileTypeInfo("jpg", "JPEG Image", "bi-file-earmark-image", true, "IMAGE")),
            Map.entry("mp4", new FileTypeInfo("mp4", "MP4 Video", "bi-file-earmark-play", true, "VIDEO")),
            Map.entry("txt", new FileTypeInfo("txt", "Text File", "bi-file-earmark-text", true, "TEXT")),
            Map.entry("link", new FileTypeInfo("link", "External Link", "bi-link-45deg", false, "LINK")),
            Map.entry(UNKNOWN_KEY, new FileTypeInfo(UNKNOWN_KEY, "Unknown File", "bi-file-earmark", false, "OTHER"))
    );

    private final ConcurrentMap<String, FileTypeInfo> cache = new ConcurrentHashMap<>();

    public FileTypeInfo getFileTypeInfo(String extension) {
        String normalized = normalizeExtension(extension);
        String key = DEFINITIONS.containsKey(normalized) ? normalized : UNKNOWN_KEY;
        return cache.computeIfAbsent(key, DEFINITIONS::get);
    }

    public int cacheSize() {
        return cache.size();
    }

    private String normalizeExtension(String extension) {
        if (extension == null) {
            return UNKNOWN_KEY;
        }
        String trimmed = extension.trim().toLowerCase(Locale.ROOT);
        if (trimmed.startsWith(".")) {
            trimmed = trimmed.substring(1);
        }
        return trimmed.isEmpty() ? UNKNOWN_KEY : trimmed;
    }
}
