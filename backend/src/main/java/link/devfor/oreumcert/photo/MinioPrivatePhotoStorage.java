package link.devfor.oreumcert.photo;

import io.minio.GetPresignedObjectUrlArgs;
import io.minio.MinioClient;
import io.minio.http.Method;
import java.time.Duration;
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
}
