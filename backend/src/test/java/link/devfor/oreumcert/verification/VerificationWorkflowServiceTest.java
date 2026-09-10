package link.devfor.oreumcert.verification;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import link.devfor.oreumcert.progress.BadgeReconciliationService;
import org.junit.jupiter.api.Test;

class VerificationWorkflowServiceTest {
    @Test
    void persistsTransitionAndAuditRecordTogether() {
        var verifications = mock(VerificationRecordRepository.class);
        var audits = mock(VerificationAuditRecordRepository.class);
        var badges = mock(BadgeReconciliationService.class);
        var record = VerificationRecord.create("starter", UUID.randomUUID(), Instant.EPOCH);
        record.transitionTo(VerificationStatus.PROCESSING, null, Instant.EPOCH);
        record.transitionTo(VerificationStatus.REVIEW_PENDING, null, Instant.EPOCH);
        when(verifications.findById(record.getId())).thenReturn(Optional.of(record));

        new VerificationWorkflowService(verifications, audits, badges).transition(record.getId(), VerificationStatus.APPROVED,
                "admin", "현장 증빙 검토 완료", Instant.EPOCH.plusSeconds(1));

        verify(verifications).save(record);
        verify(audits).save(any(VerificationAuditRecord.class));
        verify(badges).reconcile("starter", Instant.EPOCH.plusSeconds(1));
    }
}
