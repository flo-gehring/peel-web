package de.flogehring.peelserver.impl.filestorage;

import de.flogehring.peelserver.impl.monitoring.OperationMetrics;
import de.flogehring.peelserver.impl.monitoring.OperationMetrics.StorageFailure;
import io.minio.BucketExistsArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.function.Consumer;

@Service
@RequiredArgsConstructor
public class StorageService {
    private final MinioClient minioClient;
    private final OperationMetrics metrics;

    public void uploadFile(
            String bucketName,
            String objectId,
            InputStream inputStream,
            long size,
            String contentType
    ) {
        try {
            ensureBucketExists(bucketName);
            minioClient.putObject(
                    PutObjectArgs.builder().bucket(bucketName)
                            .object(objectId)
                            .stream(inputStream, size, -1)
                            .contentType(contentType)
                            .build());
        } catch (Exception e) {
            metrics.dependency("storage_write", OperationMetrics.Failure.STORAGE_WRITE_FAILED);
            throw new StorageFailure(OperationMetrics.Failure.STORAGE_WRITE_FAILED, e);
        }
        metrics.dependency("storage_write", null);
    }

    public void deleteFilesWithPrefix(String bucket, String jobId) {
        try {
            if (!minioClient.bucketExists(BucketExistsArgs.builder().bucket(bucket).build())) return;
            var objects = minioClient.listObjects(io.minio.ListObjectsArgs.builder().bucket(bucket).prefix(jobId).recursive(true).build());
            for (var object : objects) {
                String name = object.get().objectName();
                // Job objects use either the exact UUID (CSV) or UUID_record.pdf; never delete a neighbouring job.
                if (name.equals(jobId) || name.startsWith(jobId + "_"))
                    minioClient.removeObject(io.minio.RemoveObjectArgs.builder().bucket(bucket).object(name).build());
            }
        } catch (Exception exception) {
            metrics.dependency("storage_delete", OperationMetrics.Failure.STORAGE_WRITE_FAILED);
            throw new StorageFailure(OperationMetrics.Failure.STORAGE_WRITE_FAILED, exception);
        }
        metrics.dependency("storage_delete", null);
    }

    private void ensureBucketExists(String bucketName) throws Exception {
        if (!minioClient.bucketExists(BucketExistsArgs.builder().bucket(bucketName).build())) {
            minioClient.makeBucket(MakeBucketArgs.builder().bucket(bucketName).build());
        }
    }

    public void processFile(String bucketName, String objectId, Consumer<InputStream> fileProcessor) {
        try (InputStream stream = openFile(bucketName, objectId)) {
            fileProcessor.accept(stream);
        } catch (IOException exception) {
            throw new StorageFailure(OperationMetrics.Failure.STORAGE_READ_FAILED, exception);
        }
    }

    public InputStream openFile(String bucketName, String objectId) {
        try {
            return new ObservedStream(minioClient.getObject(io.minio.GetObjectArgs.builder()
                    .bucket(bucketName).object(objectId).build()));
        } catch (Exception e) {
            metrics.dependency("storage_read", OperationMetrics.Failure.STORAGE_READ_FAILED);
            throw new StorageFailure(OperationMetrics.Failure.STORAGE_READ_FAILED, e);
        }
    }

    private class ObservedStream extends FilterInputStream {
        private boolean recorded;
        private boolean closed;

        ObservedStream(InputStream stream) {
            super(stream);
        }

        @Override
        public int read() {
            try {
                return in.read();
            } catch (IOException exception) {
                throw failed(exception);
            }
        }

        @Override
        public int read(byte[] bytes, int offset, int length) {
            try {
                return in.read(bytes, offset, length);
            } catch (IOException exception) {
                throw failed(exception);
            }
        }

        @Override
        public void close() {
            if (closed) return;
            closed = true;
            try {
                super.close();
            } catch (IOException exception) {
                throw failed(exception);
            }
            if (!recorded) {
                recorded = true;
                metrics.dependency("storage_read", null);
            }
        }

        private StorageFailure failed(IOException exception) {
            if (!recorded) {
                recorded = true;
                metrics.dependency("storage_read", OperationMetrics.Failure.STORAGE_READ_FAILED);
            }
            return new StorageFailure(OperationMetrics.Failure.STORAGE_READ_FAILED, exception);
        }
    }
}
