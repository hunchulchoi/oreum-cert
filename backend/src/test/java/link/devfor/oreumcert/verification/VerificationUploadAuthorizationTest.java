package link.devfor.oreumcert.verification;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import link.devfor.oreumcert.location.LocationChallenge;
import link.devfor.oreumcert.location.LocationChallengeRepository;
import link.devfor.oreumcert.location.LocationDecision;
import link.devfor.oreumcert.location.LocationVerdict;
import org.junit.jupiter.api.Test;

class VerificationUploadAuthorizationTest {
    @Test
    void permitsOnlyOwnerOfAnUploadedVerification() {
        var records = mock(VerificationRecordRepository.class);
        var record = VerificationRecord.create("starter", UUID.randomUUID(), Instant.EPOCH);
        when(records.findById(record.getId())).thenReturn(Optional.of(record));
        new VerificationUploadAuthorization(records, mock(LocationChallengeRepository.class))
                .requireOwnerCanUpload("starter", record.getId());
    }

    @Test
    void rejectsAnotherUserOrNonUploadStatus() {
        var records = mock(VerificationRecordRepository.class);
        var record = VerificationRecord.create("starter", UUID.randomUUID(), Instant.EPOCH);
        when(records.findById(record.getId())).thenReturn(Optional.of(record));
        assertThatThrownBy(() -> new VerificationUploadAuthorization(records, mock(LocationChallengeRepository.class))
                .requireOwnerCanUpload("other", record.getId()))
                .isInstanceOf(VerificationUploadDeniedException.class);
    }

    @Test
    void permitsOwnerToCheckAnEquivalentRetryWhileReviewIsPending() {
        var records = mock(VerificationRecordRepository.class);
        var record = VerificationRecord.create("starter", UUID.randomUUID(), Instant.EPOCH);
        record.transitionTo(VerificationStatus.PROCESSING, null, Instant.EPOCH);
        record.transitionTo(VerificationStatus.REVIEW_PENDING, null, Instant.EPOCH);
        when(records.findById(record.getId())).thenReturn(Optional.of(record));

        new VerificationUploadAuthorization(records, mock(LocationChallengeRepository.class))
                .requireOwnerCanUpload("starter", record.getId());
    }

    @Test
    void rejectsPhotoUploadForAnOutOfRangeLocationVerdict() {
        var records = mock(VerificationRecordRepository.class);
        var challenges = mock(LocationChallengeRepository.class);
        var oreumId = UUID.randomUUID();
        var challenge = LocationChallenge.issue("starter", oreumId, UUID.randomUUID(), "hash", Instant.MAX);
        challenge.consume("key", new LocationDecision(LocationVerdict.OUT_OF_RANGE, "OUT_OF_RANGE", 100, 10, 0),
                Instant.EPOCH, 1);
        var record = VerificationRecord.create("starter", oreumId, challenge.getId(), Instant.EPOCH);
        when(records.findById(record.getId())).thenReturn(Optional.of(record));
        when(challenges.findById(challenge.getId())).thenReturn(Optional.of(challenge));

        assertThatThrownBy(() -> new VerificationUploadAuthorization(records, challenges)
                .requireOwnerCanUpload("starter", record.getId()))
                .isInstanceOf(VerificationUploadDeniedException.class);
    }
}
