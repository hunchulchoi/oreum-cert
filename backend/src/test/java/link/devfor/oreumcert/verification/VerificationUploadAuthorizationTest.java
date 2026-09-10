package link.devfor.oreumcert.verification;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class VerificationUploadAuthorizationTest {
    @Test
    void permitsOnlyOwnerOfAnUploadedVerification() {
        var records = mock(VerificationRecordRepository.class);
        var record = VerificationRecord.create("starter", UUID.randomUUID(), Instant.EPOCH);
        when(records.findById(record.getId())).thenReturn(Optional.of(record));
        new VerificationUploadAuthorization(records).requireOwnerCanUpload("starter", record.getId());
    }

    @Test
    void rejectsAnotherUserOrNonUploadStatus() {
        var records = mock(VerificationRecordRepository.class);
        var record = VerificationRecord.create("starter", UUID.randomUUID(), Instant.EPOCH);
        when(records.findById(record.getId())).thenReturn(Optional.of(record));
        assertThatThrownBy(() -> new VerificationUploadAuthorization(records).requireOwnerCanUpload("other", record.getId()))
                .isInstanceOf(VerificationUploadDeniedException.class);
    }

    @Test
    void permitsOwnerToCheckAnEquivalentRetryWhileReviewIsPending() {
        var records = mock(VerificationRecordRepository.class);
        var record = VerificationRecord.create("starter", UUID.randomUUID(), Instant.EPOCH);
        record.transitionTo(VerificationStatus.PROCESSING, null, Instant.EPOCH);
        record.transitionTo(VerificationStatus.REVIEW_PENDING, null, Instant.EPOCH);
        when(records.findById(record.getId())).thenReturn(Optional.of(record));

        new VerificationUploadAuthorization(records).requireOwnerCanUpload("starter", record.getId());
    }
}
