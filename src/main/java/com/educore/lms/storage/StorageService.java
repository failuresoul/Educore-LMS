package com.educore.lms.storage;

import org.springframework.core.io.Resource;
import org.springframework.web.multipart.MultipartFile;

/**
 * Design Pattern: Adapter - Target storage service interface decoupling application modules from underlying storage providers.
 */
public interface StorageService {

    StoredFile store(MultipartFile file, String folder);

    Resource load(String storageKey);

    void delete(String storageKey);

    String publicUrl(String storageKey);
}
