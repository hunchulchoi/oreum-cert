package link.devfor.oreumcert.verification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class VerificationAuditQueryServiceTest {
    @Test
    void returnsImmutableAuditEntriesInTransitionOrder() {
        var audits = mock(VerificationAuditRecordRepository.class);
        var verificationId = UUID.randomUUID();
        var audit = VerificationAuditRecord.create(verificationId, VerificationStatus.REVIEW_PENDING,
                VerificationStatus.APPROVED, "admin", "현장 증빙 검토 완료", Instant.EPOCH);
        when(audits.findByVerificationIdOrderByCreatedAtAsc(verificationId)).thenReturn(List.of(audit));

        assertThat(new VerificationAuditQueryService(audits).entries(verificationId))
                .containsExactly(new VerificationAuditQueryService.Entry(VerificationStatus.REVIEW_PENDING,
                        VerificationStatus.APPROVED, "admin", "현장 증빙 검토 완료", Instant.EPOCH));
    }
}
