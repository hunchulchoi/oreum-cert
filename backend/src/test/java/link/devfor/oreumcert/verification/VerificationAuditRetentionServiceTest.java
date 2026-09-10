package link.devfor.oreumcert.verification;

import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class VerificationAuditRetentionServiceTest {

    @Test
    @DisplayName("30일보다 오래된 비식별 감사 이력만 정리한다")
    void purgesOnlyRecordsOlderThanThirtyDays() {
        var audits = mock(VerificationAuditRecordRepository.class);
        var cutoff = Instant.parse("2026-08-11T00:00:00Z");
        when(audits.deleteByCreatedAtBefore(cutoff)).thenReturn(3L);

        var purged = new VerificationAuditRetentionService(audits)
                .purge(Instant.parse("2026-09-10T00:00:00Z"));

        assertThat(purged).isEqualTo(3);
        verify(audits).deleteByCreatedAtBefore(cutoff);
    }
}
