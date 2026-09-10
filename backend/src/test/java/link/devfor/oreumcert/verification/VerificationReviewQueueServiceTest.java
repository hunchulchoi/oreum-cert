package link.devfor.oreumcert.verification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import link.devfor.oreumcert.location.LocationChallenge;
import link.devfor.oreumcert.location.LocationChallengeRepository;
import link.devfor.oreumcert.location.LocationDecision;
import link.devfor.oreumcert.location.LocationVerdict;
import link.devfor.oreumcert.photo.PhotoRecord;
import link.devfor.oreumcert.photo.PhotoRecordRepository;
import org.junit.jupiter.api.Test;

class VerificationReviewQueueServiceTest {
    @Test
    void mapsOnlyRequestedStatusIntoReviewerSafeItems() {
        var records = mock(VerificationRecordRepository.class);
        var challenges = mock(LocationChallengeRepository.class);
        var photos = mock(PhotoRecordRepository.class);
        var oreumId = UUID.randomUUID();
        var challenge = LocationChallenge.issue("starter", oreumId, UUID.randomUUID(), "hash", Instant.MAX);
        challenge.consume("key", new LocationDecision(LocationVerdict.REVIEW_REQUIRED, "LOW_ACCURACY", 100, 60, 0), Instant.EPOCH, 2);
        var record = VerificationRecord.create("starter", oreumId, challenge.getId(), Instant.EPOCH);
        record.transitionTo(VerificationStatus.PROCESSING, null, Instant.EPOCH);
        record.transitionTo(VerificationStatus.REVIEW_PENDING, null, Instant.EPOCH);
        when(records.findByStatusOrderByUpdatedAtAsc(VerificationStatus.REVIEW_PENDING)).thenReturn(List.of(record));
        when(challenges.findById(challenge.getId())).thenReturn(java.util.Optional.of(challenge));

        when(photos.findByVerificationIdOrderByUploadedAtAsc(record.getId())).thenReturn(List.of());

        var items = new VerificationReviewQueueService(records, challenges, photos).items(VerificationStatus.REVIEW_PENDING);

        assertThat(items).singleElement().satisfies(item -> {
            assertThat(item.verificationId()).isEqualTo(record.getId());
            assertThat(item.userRef()).isEqualTo("starter");
            assertThat(item.status()).isEqualTo(VerificationStatus.REVIEW_PENDING);
            assertThat(item.location()).isEqualTo(new VerificationReviewQueueService.LocationSummary(
                    LocationVerdict.REVIEW_REQUIRED, "LOW_ACCURACY", 100, 60, 0L, 2));
        });
    }

    @Test
    void exposesOnlyAnonymizedDuplicatePhotoEvidenceForAnotherVerification() {
        var records = mock(VerificationRecordRepository.class);
        var challenges = mock(LocationChallengeRepository.class);
        var photos = mock(PhotoRecordRepository.class);
        var record = VerificationRecord.create("starter", UUID.randomUUID(), Instant.EPOCH);
        record.transitionTo(VerificationStatus.PROCESSING, null, Instant.EPOCH);
        record.transitionTo(VerificationStatus.REVIEW_PENDING, null, Instant.EPOCH);
        var hash = "a".repeat(64);
        var photo = PhotoRecord.create("starter", record.getId(), "private/current.webp", "image/webp", 10, hash, Instant.EPOCH);
        when(records.findByStatusOrderByUpdatedAtAsc(VerificationStatus.REVIEW_PENDING)).thenReturn(List.of(record));
        when(photos.findByVerificationIdOrderByUploadedAtAsc(record.getId())).thenReturn(List.of(photo));
        when(photos.countByContentHashAndVerificationIdNot(hash, record.getId())).thenReturn(2L);

        var items = new VerificationReviewQueueService(records, challenges, photos).items(VerificationStatus.REVIEW_PENDING);

        assertThat(items).singleElement().satisfies(item ->
                assertThat(item.duplicatePhoto()).isEqualTo(
                        new VerificationReviewQueueService.DuplicatePhotoSummary(true, 2)));
    }
}
