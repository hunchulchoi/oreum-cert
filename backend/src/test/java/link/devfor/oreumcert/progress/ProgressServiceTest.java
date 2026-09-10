package link.devfor.oreumcert.progress;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.UUID;
import link.devfor.oreumcert.verification.VerificationRecordRepository;
import link.devfor.oreumcert.verification.VerificationStatus;
import org.junit.jupiter.api.Test;

class ProgressServiceTest {
    @Test
    void derivesOneSharedProgressSnapshotFromApprovedOreums() {
        var verifications = mock(VerificationRecordRepository.class);
        var first = UUID.randomUUID();
        var second = UUID.randomUUID();
        when(verifications.findDistinctOreumIdsByUserRefAndStatus("starter", VerificationStatus.APPROVED))
                .thenReturn(List.of(first, second));

        var progress = new ProgressService(verifications).snapshot("starter");

        assertThat(progress.approvedOreums()).isEqualTo(2);
        assertThat(progress.totalOreums()).isEqualTo(100);
        assertThat(progress.earnedBadges()).containsExactly(1);
    }
}
