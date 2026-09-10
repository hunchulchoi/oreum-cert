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

class VerificationRecordQueryServiceTest {
    @Test
    void returnsOnlyOwnersVerificationSummaries() {
        var records = mock(VerificationRecordRepository.class);
        var challenges = mock(LocationChallengeRepository.class);
        var photos = mock(PhotoRecordRepository.class);
        var record = VerificationRecord.create("starter", UUID.randomUUID(), Instant.EPOCH);
        when(records.findByUserRefOrderByUpdatedAtDesc("starter")).thenReturn(List.of(record));
        when(photos.findByVerificationIdOrderByUploadedAtAsc(record.getId())).thenReturn(List.of());

        var result = new VerificationRecordQueryService(records, challenges, photos).mine("starter");

        assertThat(result).singleElement().satisfies(summary -> {
            assertThat(summary.verificationId()).isEqualTo(record.getId());
            assertThat(summary.status()).isEqualTo(VerificationStatus.UPLOADED);
            assertThat(summary.album().photos()).isEmpty();
        });
    }

    @Test
    void returnsPrivateAlbumAndMinimizedLocationEvidenceForTheOwner() {
        var records = mock(VerificationRecordRepository.class);
        var challenges = mock(LocationChallengeRepository.class);
        var photos = mock(PhotoRecordRepository.class);
        var challengeId = UUID.randomUUID();
        var record = VerificationRecord.create("starter", UUID.randomUUID(), challengeId, Instant.EPOCH);
        var challenge = LocationChallenge.issue("starter", record.getOreumId(), UUID.randomUUID(), "hash", Instant.MAX);
        challenge.consume("attempt-1", new LocationDecision(LocationVerdict.QUALIFIED, "WITHIN_POLICY", 20, 10, 3),
                Instant.EPOCH, 1);
        var cover = PhotoRecord.create("starter", record.getId(), "private/photo.jpg", "image/jpeg", 1,
                "a".repeat(64), true, Instant.EPOCH);
        when(records.findByUserRefOrderByUpdatedAtDesc("starter")).thenReturn(List.of(record));
        when(challenges.findById(challengeId)).thenReturn(java.util.Optional.of(challenge));
        when(photos.findByVerificationIdOrderByUploadedAtAsc(record.getId())).thenReturn(List.of(cover));

        var summary = new VerificationRecordQueryService(records, challenges, photos).mine("starter").getFirst();

        assertThat(summary.album().photos()).containsExactly(new VerificationRecordQueryService.Photo(
                cover.getId(), true, "image/jpeg"));
        assertThat(summary.location()).isEqualTo(new VerificationRecordQueryService.LocationSummary(
                LocationVerdict.QUALIFIED, "WITHIN_POLICY", 20, 10, 3L, 1));
    }
}
