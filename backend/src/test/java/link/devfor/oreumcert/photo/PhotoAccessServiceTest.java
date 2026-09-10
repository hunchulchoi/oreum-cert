package link.devfor.oreumcert.photo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PhotoAccessServiceTest {
    @Test
    void issuesShortLivedLinkOnlyToThePhotoOwner() {
        var records = mock(PhotoRecordRepository.class);
        var storage = mock(MinioPrivatePhotoStorage.class);
        var photo = PhotoRecord.create("starter", UUID.randomUUID(), "private/verifications/a/01.jpg", "image/jpeg", 1, Instant.EPOCH);
        when(records.findById(photo.getId())).thenReturn(Optional.of(photo));
        when(storage.readUrl(any(), any())).thenReturn("https://storage.example/signed");

        assertThat(new PhotoAccessService(records, storage).link(photo.getId(), photo.getVerificationId(), "starter", false))
                .isEqualTo("https://storage.example/signed");
    }

    @Test
    void refusesAnotherUsersPhoto() {
        var records = mock(PhotoRecordRepository.class);
        var storage = mock(MinioPrivatePhotoStorage.class);
        var photo = PhotoRecord.create("starter", UUID.randomUUID(), "private/verifications/a/01.jpg", "image/jpeg", 1, Instant.EPOCH);
        when(records.findById(photo.getId())).thenReturn(Optional.of(photo));

        assertThatThrownBy(() -> new PhotoAccessService(records, storage).link(photo.getId(), photo.getVerificationId(), "other", false))
                .isInstanceOf(PhotoAccessDeniedException.class);
    }

    @Test
    void permitsAnAdministratorAndCapsLinkAtTwoMinutes() {
        var records = mock(PhotoRecordRepository.class);
        var storage = mock(MinioPrivatePhotoStorage.class);
        var photo = PhotoRecord.create("starter", UUID.randomUUID(), "private/verifications/a/01.jpg", "image/jpeg", 1, Instant.EPOCH);
        when(records.findById(photo.getId())).thenReturn(Optional.of(photo));
        when(storage.readUrl(any(), any())).thenReturn("https://storage.example/signed");

        new PhotoAccessService(records, storage).link(photo.getId(), photo.getVerificationId(), "admin", true);

        org.mockito.Mockito.verify(storage).readUrl(any(), org.mockito.ArgumentMatchers.eq(Duration.ofSeconds(120)));
    }

    @Test
    void issuesThumbnailLinkOnlyToThePhotoOwner() {
        var records = mock(PhotoRecordRepository.class);
        var storage = mock(MinioPrivatePhotoStorage.class);
        var photo = PhotoRecord.create("starter", UUID.randomUUID(), "private/verifications/a/01.jpg", "image/jpeg", 1, Instant.EPOCH);
        when(records.findById(photo.getId())).thenReturn(Optional.of(photo));
        when(storage.readUrl(any(), any())).thenReturn("https://storage.example/thumbnail-signed");

        assertThat(new PhotoAccessService(records, storage).thumbnailLink(photo.getId(), photo.getVerificationId(), "starter", false))
                .isEqualTo("https://storage.example/thumbnail-signed");
        org.mockito.Mockito.verify(storage).readUrl(org.mockito.ArgumentMatchers.eq("private/verifications/a/01.thumb.png"),
                org.mockito.ArgumentMatchers.eq(Duration.ofSeconds(120)));
    }
}
