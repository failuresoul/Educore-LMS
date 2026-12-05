package com.educore.lms.storage;

import com.cloudinary.Cloudinary;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class StorageConfig {

    @Bean
    @ConditionalOnProperty(name = "app.storage.type", havingValue = "local", matchIfMissing = true)
    public StorageService localFileStorageAdapter(
            @Value("${app.storage.local-dir:./uploads}") String localDir
    ) {
        return new LocalFileStorageAdapter(localDir);
    }

    @Bean
    @ConditionalOnProperty(name = "app.storage.type", havingValue = "cloudinary")
    public Cloudinary cloudinary(
            @Value("${CLOUDINARY_URL:}") String cloudinaryUrl
    ) {
        if (cloudinaryUrl != null && !cloudinaryUrl.isBlank()) {
            return new Cloudinary(cloudinaryUrl);
        }
        return new Cloudinary();
    }

    @Bean
    @ConditionalOnProperty(name = "app.storage.type", havingValue = "cloudinary")
    public StorageService cloudinaryStorageAdapter(Cloudinary cloudinary) {
        return new CloudinaryStorageAdapter(cloudinary);
    }
}
