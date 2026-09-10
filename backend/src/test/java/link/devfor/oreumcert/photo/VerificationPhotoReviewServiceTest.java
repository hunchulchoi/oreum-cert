package link.devfor.oreumcert.photo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class VerificationPhotoReviewServiceTest {
    @Test
    void returnsShortLivedThumbnailsInUploadOrder() {
        var records = mock(PhotoRecordRepository.class);
        var access = mock(PhotoAccessService.class);
        var verificationId = UUID.randomUUID();
        var photo = PhotoRecord.create("starter", verificationId, "private/verifications/a/01.png", "image/png", 1, Instant.EPOCH);
        when(records.findByVerificationIdOrderByUploadedAtAsc(verificationId)).thenReturn(List.of(photo));
        when(access.thumbnailLink(photo.getId(), verificationId, "admin", true)).thenReturn("https://storage.example/thumb");

        var items = new VerificationPhotoReviewService(records, access).items(verificationId);

        assertThat(items).containsExactly(new VerificationPhotoReviewService.Item(photo.getId(), "image/png", "https://storage.example/thumb"));
    }
}
