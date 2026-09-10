package link.devfor.oreumcert.photo;

import io.minio.GetPresignedObjectUrlArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.RemoveObjectArgs;
import io.minio.http.Method;
import java.time.Duration;
import java.io.InputStream;
import java.util.concurrent.TimeUnit;

public final class MinioPrivatePhotoStorage {
    private final MinioClient client;
    private final String bucket;

    public MinioPrivatePhotoStorage(MinioClient client, String bucket) {
        this.client = client;
        this.bucket = bucket;
    }

    public String readUrl(String objectKey, Duration requestedExpiry) {
        try {
            long seconds = PhotoAccessLinkPolicy.expiry(requestedExpiry).toSeconds();
            return client.getPresignedObjectUrl(GetPresignedObjectUrlArgs.builder()
                    .method(Method.GET).bucket(bucket).object(objectKey).expiry((int) seconds, TimeUnit.SECONDS).build());
        } catch (Exception exception) {
            throw new IllegalStateException("사진 접근 링크를 만들 수 없습니다.", exception);
        }
    }

    public void put(String objectKey, String contentType, long sizeBytes, InputStream stream) {
        try {
            client.putObject(PutObjectArgs.builder().bucket(bucket).object(objectKey)
                    .contentType(contentType).stream(stream, sizeBytes, -1).build());
        } catch (Exception exception) {
            throw new IllegalStateException("사진을 비공개 저장소에 저장할 수 없습니다.", exception);
        }
    }

    public void delete(String objectKey) {
        try {
            client.removeObject(RemoveObjectArgs.builder().bucket(bucket).object(objectKey).build());
        } catch (Exception exception) {
            throw new IllegalStateException("비공개 사진을 정리할 수 없습니다.", exception);
        }
    }
}
