package com.educore.lms.storage;

import org.springframework.core.io.Resource;
import org.springframework.web.multipart.MultipartFile;

/**
 * Target interface for file storage operations across local and cloud providers.
 */
public interface StorageService {

    StoredFile store(MultipartFile file, String folder);

    Resource load(String storageKey);

    void delete(String storageKey);

    String publicUrl(String storageKey);
}
