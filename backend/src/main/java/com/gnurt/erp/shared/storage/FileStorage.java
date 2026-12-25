package com.gnurt.erp.shared.storage;

/**
 * Storage-agnostic object store contract (issue #34). Implementations: MinIO (production) and
 * local filesystem (hermetic dev/test fallback).
 */
public interface FileStorage {

    /**
     * Stores the given bytes under {@code key} and returns the resolved object descriptor.
     */
    StoredObject put(String key, byte[] content, String contentType);

    /**
     * Reads the object stored under {@code key}; returns {@code null} when it does not exist.
     */
    byte[] get(String key);

    void remove(String key);

    String bucket();

    record StoredObject(String bucket, String key, long sizeBytes) {
    }
}
