package link.devfor.oreumcert.verification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class VerificationCreationServiceTest {
    @Test
    void createsAnUploadedVerificationForTheRequestingUserAndOreum() {
        var records = mock(VerificationRecordRepository.class);
        var service = new VerificationCreationService(records);

        var verification = service.create("starter", UUID.randomUUID(), Instant.EPOCH);

        assertThat(verification.getStatus()).isEqualTo(VerificationStatus.UPLOADED);
        verify(records).save(any(VerificationRecord.class));
    }
}
