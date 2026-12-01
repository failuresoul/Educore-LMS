package com.educore.lms.storage;

import com.cloudinary.Cloudinary;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.StringUtils;

/**
 * Selects the active {@link StorageService} adapter based on {@code app.storage.type}.
 */
@Configuration
public class StorageConfig {

    @Bean
    @ConditionalOnProperty(prefix = "app.storage", name = "type", havingValue = "local", matchIfMissing = true)
    public StorageService localStorageService(
            @Value("${app.storage.local-dir:./uploads}") String localDir
    ) {
        return new LocalFileStorageAdapter(localDir);
    }

    @Bean
    @ConditionalOnProperty(prefix = "app.storage", name = "type", havingValue = "cloudinary")
    public StorageService cloudinaryStorageService(
            @Value("${CLOUDINARY_URL:}") String cloudinaryUrl
    ) {
        if (!StringUtils.hasText(cloudinaryUrl)) {
            throw new IllegalStateException("CLOUDINARY_URL must be configured when app.storage.type is cloudinary");
        }
        return new CloudinaryStorageAdapter(new Cloudinary(cloudinaryUrl));
    }
}
