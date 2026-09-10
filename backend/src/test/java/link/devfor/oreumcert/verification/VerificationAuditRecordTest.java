package link.devfor.oreumcert.verification;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class VerificationAuditRecordTest {
    @Test
    void capturesAnImmutableTransitionSnapshot() {
        var audit = VerificationAuditRecord.create(UUID.randomUUID(), VerificationStatus.REVIEW_PENDING,
                VerificationStatus.APPROVED, "admin", "현장 증빙 검토 완료", Instant.EPOCH);

        assertThat(audit.getFromStatus()).isEqualTo(VerificationStatus.REVIEW_PENDING);
        assertThat(audit.getToStatus()).isEqualTo(VerificationStatus.APPROVED);
        assertThat(audit.getReason()).isEqualTo("현장 증빙 검토 완료");
    }
}
