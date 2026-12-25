package com.gnurt.erp.shared.storage;

import com.gnurt.erp.shared.exception.AppException;
import com.gnurt.erp.shared.exception.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * Local filesystem fallback for object storage. Keeps the exact same contract as the MinIO
 * adapter so tests and dev machines without MinIO behave identically.
 */
public class LocalFileStorage implements FileStorage {

    private static final Logger log = LoggerFactory.getLogger(LocalFileStorage.class);

    private final Path root;
    private final String bucket;

    public LocalFileStorage(StorageProperties properties) {
        this.bucket = properties.getMinio().getBucket();
        this.root = Paths.get(properties.getLocalDir()).toAbsolutePath().normalize();
        try {
            Files.createDirectories(root);
        } catch (IOException ex) {
            throw new IllegalStateException("Unable to create the local storage directory " + root, ex);
        }
    }

    @Override
    public StoredObject put(String key, byte[] content, String contentType) {
        Path target = resolve(key);
        try {
            Files.createDirectories(target.getParent());
            Files.write(target, content);
            return new StoredObject(bucket, key, content.length);
        } catch (IOException ex) {
            log.error("Local storage write failed for {}", key, ex);
            throw new AppException(ErrorCode.INTERNAL_ERROR, "Unable to store the attachment file");
        }
    }

    @Override
    public byte[] get(String key) {
        Path target = resolve(key);
        if (!Files.isRegularFile(target)) {
            return null;
        }
        try {
            return Files.readAllBytes(target);
        } catch (IOException ex) {
            log.error("Local storage read failed for {}", key, ex);
            throw new AppException(ErrorCode.INTERNAL_ERROR, "Unable to read the attachment file");
        }
    }

    @Override
    public void remove(String key) {
        try {
            Files.deleteIfExists(resolve(key));
        } catch (IOException ex) {
            log.warn("Could not delete local object {}", key, ex);
        }
    }

    @Override
    public String bucket() {
        return bucket;
    }

    private Path resolve(String key) {
        Path target = root.resolve(key).normalize();
        if (!target.startsWith(root)) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "Invalid storage key");
        }
        return target;
    }
}
