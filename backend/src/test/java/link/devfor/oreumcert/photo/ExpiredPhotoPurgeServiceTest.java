package link.devfor.oreumcert.photo;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ExpiredPhotoPurgeServiceTest {
    @Test
    void removesOriginalAndThumbnailBeforeDeletingExpiredMetadata() {
        var records = mock(PhotoRecordRepository.class);
        var storage = mock(MinioPrivatePhotoStorage.class);
        var photo = PhotoRecord.create("starter", UUID.randomUUID(), "private/verifications/a/01.jpg", "image/jpeg", 1,
                Instant.parse("2026-01-01T00:00:00Z"));
        when(records.findByExpiresAtBefore(any())).thenReturn(List.of(photo));

        int purged = new ExpiredPhotoPurgeService(records, storage).purge(Instant.parse("2026-01-09T00:00:01Z"));

        org.assertj.core.api.Assertions.assertThat(purged).isEqualTo(1);
        verify(storage).delete("private/verifications/a/01.jpg");
        verify(storage).delete("private/verifications/a/01.thumb.png");
        verify(records).delete(photo);
    }

    @Test
    void retainsMetadataWhenObjectCleanupFails() {
        var records = mock(PhotoRecordRepository.class);
        var storage = mock(MinioPrivatePhotoStorage.class);
        var photo = PhotoRecord.create("starter", UUID.randomUUID(), "private/verifications/a/01.jpg", "image/jpeg", 1,
                Instant.parse("2026-01-01T00:00:00Z"));
        when(records.findByExpiresAtBefore(any())).thenReturn(List.of(photo));
        doThrow(new IllegalStateException("minio unavailable")).when(storage).delete(photo.getObjectKey());

        new ExpiredPhotoPurgeService(records, storage).purge(Instant.parse("2026-01-09T00:00:01Z"));

        verify(records, never()).delete(photo);
    }
}
