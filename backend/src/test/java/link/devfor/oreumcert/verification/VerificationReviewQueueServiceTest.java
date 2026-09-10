package link.devfor.oreumcert.verification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class VerificationReviewQueueServiceTest {
    @Test
    void mapsOnlyRequestedStatusIntoReviewerSafeItems() {
        var records = mock(VerificationRecordRepository.class);
        var record = VerificationRecord.create("starter", UUID.randomUUID(), Instant.EPOCH);
        record.transitionTo(VerificationStatus.PROCESSING, null, Instant.EPOCH);
        record.transitionTo(VerificationStatus.REVIEW_PENDING, null, Instant.EPOCH);
        when(records.findByStatusOrderByUpdatedAtAsc(VerificationStatus.REVIEW_PENDING)).thenReturn(List.of(record));

        var items = new VerificationReviewQueueService(records).items(VerificationStatus.REVIEW_PENDING);

        assertThat(items).singleElement().satisfies(item -> {
            assertThat(item.verificationId()).isEqualTo(record.getId());
            assertThat(item.userRef()).isEqualTo("starter");
            assertThat(item.status()).isEqualTo(VerificationStatus.REVIEW_PENDING);
        });
    }
}
