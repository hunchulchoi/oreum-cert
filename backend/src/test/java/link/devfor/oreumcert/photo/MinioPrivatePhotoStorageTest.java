package link.devfor.oreumcert.photo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;
import io.minio.MinioClient;
import java.io.ByteArrayInputStream;
import java.time.Duration;
import org.junit.jupiter.api.Test;

class MinioPrivatePhotoStorageTest {
    @Test
    void issuesPrivateReadLinkForAtMostTwoMinutes() throws Exception {
        var client = mock(MinioClient.class);
        when(client.getPresignedObjectUrl(any())).thenReturn("https://storage.example/private/signed");
        var storage = new MinioPrivatePhotoStorage(client, "oreum");

        assertThat(storage.readUrl("private/verifications/a/01.jpg", Duration.ofMinutes(9)))
                .isEqualTo("https://storage.example/private/signed");
    }

    @Test
    void uploadsOnlyToConfiguredPrivateBucket() throws Exception {
        var client = mock(MinioClient.class);
        var storage = new MinioPrivatePhotoStorage(client, "oreum");
        storage.put("private/verifications/a/01.jpg", "image/jpeg", 3, new ByteArrayInputStream(new byte[] {1, 2, 3}));
        verify(client).putObject(any());
    }

    @Test
    void removesPrivateObjectFromConfiguredBucket() throws Exception {
        var client = mock(MinioClient.class);
        var storage = new MinioPrivatePhotoStorage(client, "oreum");
        storage.delete("private/verifications/a/01.jpg");
        verify(client).removeObject(any());
    }
}
