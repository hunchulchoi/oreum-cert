package link.devfor.oreumcert.verification;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class VerificationRecordTest {
    @Test
    void recordsImmutableStatusChangesWithTheRequiredReason() {
        var record = VerificationRecord.create("starter", UUID.randomUUID(), Instant.EPOCH);

        record.transitionTo(VerificationStatus.PROCESSING, null, Instant.EPOCH.plusSeconds(1));
        record.transitionTo(VerificationStatus.REVIEW_PENDING, null, Instant.EPOCH.plusSeconds(2));
        record.transitionTo(VerificationStatus.APPROVED, "현장 증빙 검토 완료", Instant.EPOCH.plusSeconds(3));

        assertThat(record.getStatus()).isEqualTo(VerificationStatus.APPROVED);
        assertThat(record.getLastReason()).isEqualTo("현장 증빙 검토 완료");
    }
}
