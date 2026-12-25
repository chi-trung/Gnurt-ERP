package com.gnurt.erp.shared.storage;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Selects the object store adapter from {@code app.storage.type}:
 * {@code minio} (production / docker-compose) or {@code local} (default, hermetic).
 */
@Configuration
@EnableConfigurationProperties(StorageProperties.class)
public class StorageConfig {

    @Bean
    @ConditionalOnProperty(name = "app.storage.type", havingValue = "minio")
    public FileStorage minioFileStorage(StorageProperties properties) {
        return new MinioFileStorage(properties);
    }

    @Bean
    @ConditionalOnProperty(name = "app.storage.type", havingValue = "local", matchIfMissing = true)
    public FileStorage localFileStorage(StorageProperties properties) {
        return new LocalFileStorage(properties);
    }
}
