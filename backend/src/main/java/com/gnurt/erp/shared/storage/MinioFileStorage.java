package com.gnurt.erp.shared.storage;

import com.gnurt.erp.shared.exception.AppException;
import com.gnurt.erp.shared.exception.ErrorCode;
import io.minio.BucketExistsArgs;
import io.minio.GetObjectArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.RemoveObjectArgs;
import io.minio.errors.ErrorResponseException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.ByteArrayInputStream;

/**
 * MinIO adapter for the {@link FileStorage} contract (docs/00-architecture.md §4).
 * The bucket is created lazily on the first write.
 */
public class MinioFileStorage implements FileStorage {

    private static final Logger log = LoggerFactory.getLogger(MinioFileStorage.class);

    private final MinioClient client;
    private final String bucket;

    public MinioFileStorage(StorageProperties properties) {
        StorageProperties.Minio minio = properties.getMinio();
        this.bucket = minio.getBucket();
        this.client = MinioClient.builder()
                .endpoint(minio.getEndpoint())
                .credentials(minio.getAccessKey(), minio.getSecretKey())
                .build();
    }

    @Override
    public StoredObject put(String key, byte[] content, String contentType) {
        try {
            ensureBucket();
            client.putObject(PutObjectArgs.builder()
                    .bucket(bucket)
                    .object(key)
                    .contentType(contentType)
                    .stream(new ByteArrayInputStream(content), content.length, -1)
                    .build());
            return new StoredObject(bucket, key, content.length);
        } catch (Exception ex) {
            log.error("MinIO put failed for {}", key, ex);
            throw new AppException(ErrorCode.INTERNAL_ERROR, "Unable to store the attachment file");
        }
    }

    @Override
    public byte[] get(String key) {
        try (var in = client.getObject(GetObjectArgs.builder().bucket(bucket).object(key).build())) {
            return in.readAllBytes();
        } catch (ErrorResponseException ex) {
            if (ex.errorResponse() != null && "NoSuchKey".equals(ex.errorResponse().code())) {
                return null;
            }
            log.error("MinIO get failed for {}", key, ex);
            throw new AppException(ErrorCode.INTERNAL_ERROR, "Unable to read the attachment file");
        } catch (Exception ex) {
            log.error("MinIO get failed for {}", key, ex);
            throw new AppException(ErrorCode.INTERNAL_ERROR, "Unable to read the attachment file");
        }
    }

    @Override
    public void remove(String key) {
        try {
            client.removeObject(RemoveObjectArgs.builder().bucket(bucket).object(key).build());
        } catch (Exception ex) {
            log.warn("MinIO remove failed for {}", key, ex);
        }
    }

    @Override
    public String bucket() {
        return bucket;
    }

    private void ensureBucket() throws Exception {
        if (!client.bucketExists(BucketExistsArgs.builder().bucket(bucket).build())) {
            client.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());
        }
    }
}
