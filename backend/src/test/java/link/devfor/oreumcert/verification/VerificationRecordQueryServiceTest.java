package link.devfor.oreumcert.verification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class VerificationRecordQueryServiceTest {
    @Test
    void returnsOnlyOwnersVerificationSummaries() {
        var records = mock(VerificationRecordRepository.class);
        var record = VerificationRecord.create("starter", UUID.randomUUID(), Instant.EPOCH);
        when(records.findByUserRefOrderByUpdatedAtDesc("starter")).thenReturn(List.of(record));

        var result = new VerificationRecordQueryService(records).mine("starter");

        assertThat(result).singleElement().satisfies(summary -> {
            assertThat(summary.verificationId()).isEqualTo(record.getId());
            assertThat(summary.status()).isEqualTo(VerificationStatus.UPLOADED);
        });
    }
}
