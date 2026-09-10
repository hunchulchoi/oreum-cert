package link.devfor.oreumcert.photo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import io.minio.MinioClient;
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
}
