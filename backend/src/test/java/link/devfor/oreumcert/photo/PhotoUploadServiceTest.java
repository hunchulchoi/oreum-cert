package link.devfor.oreumcert.photo;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.doThrow;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.argThat;
import java.io.ByteArrayInputStream;
import java.time.Instant;
import java.util.UUID;
import java.util.List;
import org.junit.jupiter.api.Test;

class PhotoUploadServiceTest {
    @Test
    void returnsExistingUploadCountWhenRetryHasTheSameContentHashes() {
        var records = mock(PhotoRecordRepository.class);
        var verificationId = UUID.randomUUID();
        when(records.findByVerificationIdOrderByUploadedAtAsc(verificationId)).thenReturn(List.of(
                PhotoRecord.create("starter", verificationId, "private/a.webp", "image/webp", 1, "b".repeat(64), Instant.EPOCH),
                PhotoRecord.create("starter", verificationId, "private/b.webp", "image/webp", 1, "a".repeat(64), Instant.EPOCH)
        ));

        var count = new PhotoUploadService(records, mock(MinioPrivatePhotoStorage.class))
                .existingBatchCountIfEquivalent(verificationId, List.of("a".repeat(64), "b".repeat(64)));

        org.assertj.core.api.Assertions.assertThat(count).isEqualTo(2);
    }

    @Test
    void rejectsASecondPhotoBatchWithDifferentContent() {
        var records = mock(PhotoRecordRepository.class);
        var verificationId = UUID.randomUUID();
        when(records.findByVerificationIdOrderByUploadedAtAsc(verificationId)).thenReturn(List.of(
                PhotoRecord.create("starter", verificationId, "private/a.webp", "image/webp", 1, "a".repeat(64), Instant.EPOCH)
        ));

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> new PhotoUploadService(records, mock(MinioPrivatePhotoStorage.class))
                        .existingBatchCountIfEquivalent(verificationId, List.of("b".repeat(64))))
                .isInstanceOf(PhotoUploadConflictException.class);
    }

    @Test
    void persistsMetadataAfterPrivateObjectIsStored() {
        var records = mock(PhotoRecordRepository.class);
        var storage = mock(MinioPrivatePhotoStorage.class);
        var service = new PhotoUploadService(records, storage);
        service.record("starter", UUID.randomUUID(), "private/verifications/a/01.jpg", "image/jpeg", 5, Instant.EPOCH);
        verify(records).save(any(PhotoRecord.class));
    }

    @Test
    void storesPrivateObjectBeforePersistingMetadata() {
        var records = mock(PhotoRecordRepository.class);
        var storage = mock(MinioPrivatePhotoStorage.class);
        var service = new PhotoUploadService(records, storage);
        service.upload("starter", UUID.randomUUID(), "private/verifications/a/01.jpg", "image/jpeg", 3,
                new ByteArrayInputStream(new byte[] {1, 2, 3}), Instant.EPOCH);
        verify(storage).put(any(), any(), anyLong(), any());
        verify(records).save(any(PhotoRecord.class));
    }

    @Test
    void refusesInvalidPhotoBeforeCallingPrivateStorage() {
        var records = mock(PhotoRecordRepository.class);
        var storage = mock(MinioPrivatePhotoStorage.class);
        var service = new PhotoUploadService(records, storage);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.uploadChecked("starter", UUID.randomUUID(),
                "private/verifications/a/01.gif", "image/gif", 3, 10, new ByteArrayInputStream(new byte[] {1}), Instant.EPOCH))
                .isInstanceOf(IllegalArgumentException.class);
        verify(storage, never()).put(any(), any(), anyLong(), any());
    }

    @Test
    void validatesEveryPhotoBeforeStartingABatch() {
        var records = mock(PhotoRecordRepository.class);
        var storage = mock(MinioPrivatePhotoStorage.class);
        var service = new PhotoUploadService(records, storage);
        var valid = new PhotoUploadService.Upload("private/verifications/a/01.jpg", "image/jpeg", 1, 1,
                new ByteArrayInputStream(new byte[] {1}));
        var invalid = new PhotoUploadService.Upload("private/verifications/a/02.gif", "image/gif", 1, 1,
                new ByteArrayInputStream(new byte[] {1}));
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.uploadBatch("starter", UUID.randomUUID(), List.of(valid, invalid), 1, Instant.EPOCH))
                .isInstanceOf(IllegalArgumentException.class);
        verify(storage, never()).put(any(), any(), anyLong(), any());
    }

    @Test
    void removesAllAttemptedObjectsWhenABatchStorageOperationFails() {
        var records = mock(PhotoRecordRepository.class);
        var storage = mock(MinioPrivatePhotoStorage.class);
        var service = new PhotoUploadService(records, storage);
        var first = new PhotoUploadService.Upload("private/verifications/a/01.jpg", "image/jpeg", 1, 1,
                new ByteArrayInputStream(new byte[] {1}));
        var second = new PhotoUploadService.Upload("private/verifications/a/02.jpg", "image/jpeg", 1, 1,
                new ByteArrayInputStream(new byte[] {1}));
        doThrow(new IllegalStateException("minio unavailable")).when(storage).put(org.mockito.ArgumentMatchers.eq(second.objectKey()), any(), anyLong(), any());

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.uploadBatch("starter", UUID.randomUUID(), List.of(first, second), 1, Instant.EPOCH))
                .isInstanceOf(IllegalStateException.class);

        verify(storage).delete(first.objectKey());
        verify(storage).delete(second.objectKey());
    }

    @Test
    void removesPersistedMetadataWhenALaterBatchObjectStorageOperationFails() {
        var records = mock(PhotoRecordRepository.class);
        var storage = mock(MinioPrivatePhotoStorage.class);
        var service = new PhotoUploadService(records, storage);
        var first = new PhotoUploadService.Upload("private/verifications/a/01.jpg", "image/jpeg", 1, 1,
                new ByteArrayInputStream(new byte[] {1}));
        var second = new PhotoUploadService.Upload("private/verifications/a/02.jpg", "image/jpeg", 1, 1,
                new ByteArrayInputStream(new byte[] {1}));
        doThrow(new IllegalStateException("minio unavailable")).when(storage)
                .put(org.mockito.ArgumentMatchers.eq(second.objectKey()), any(), anyLong(), any());

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.uploadBatch("starter", UUID.randomUUID(),
                List.of(first, second), 1, Instant.EPOCH)).isInstanceOf(IllegalStateException.class);

        verify(records).delete(org.mockito.ArgumentMatchers.argThat(photo -> first.objectKey().equals(photo.getObjectKey())));
    }

    @Test
    void storesThumbnailBeforePersistingPhotoMetadata() {
        var records = mock(PhotoRecordRepository.class);
        var storage = mock(MinioPrivatePhotoStorage.class);
        var service = new PhotoUploadService(records, storage);
        var thumbnail = new PhotoUploadService.Thumbnail("private/verifications/a/01.thumb.png", new byte[] {1, 2});
        var upload = new PhotoUploadService.Upload("private/verifications/a/01.jpg", "image/jpeg", 1, 1,
                new ByteArrayInputStream(new byte[] {1}), thumbnail);

        service.uploadBatch("starter", UUID.randomUUID(), List.of(upload), 1, Instant.EPOCH);

        verify(storage).put(org.mockito.ArgumentMatchers.eq(thumbnail.objectKey()), org.mockito.ArgumentMatchers.eq("image/png"),
                org.mockito.ArgumentMatchers.eq(2L), any());
        verify(records).save(any(PhotoRecord.class));
    }

    @Test
    void marksOnlyTheSelectedBatchPhotoAsCover() {
        var records = mock(PhotoRecordRepository.class);
        var service = new PhotoUploadService(records, mock(MinioPrivatePhotoStorage.class));
        var first = new PhotoUploadService.Upload("private/verifications/a/01.jpg", "image/jpeg", 1, 1,
                new ByteArrayInputStream(new byte[] {1}));
        var second = new PhotoUploadService.Upload("private/verifications/a/02.jpg", "image/jpeg", 1, 1,
                new ByteArrayInputStream(new byte[] {2}));

        service.uploadBatch("starter", UUID.randomUUID(), List.of(first, second), 2, Instant.EPOCH);

        verify(records).save(argThat(photo -> first.objectKey().equals(photo.getObjectKey()) && !photo.isCover()));
        verify(records).save(argThat(photo -> second.objectKey().equals(photo.getObjectKey()) && photo.isCover()));
    }
}
