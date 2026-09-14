package link.devfor.oreumcert.verification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.UUID;
import java.util.List;
import org.junit.jupiter.api.Test;

class VerificationCreationServiceTest {
    @Test
    void createsAnUploadedVerificationForTheRequestingUserAndOreum() {
        var records = mock(VerificationRecordRepository.class);
        var service = new VerificationCreationService(records, mock(VerificationLocationLinkPolicy.class));

        var verification = service.create("starter", UUID.randomUUID(), Instant.EPOCH);

        assertThat(verification.getStatus()).isEqualTo(VerificationStatus.UPLOADED);
        verify(records).save(any(VerificationRecord.class));
    }

    @Test
    void returnsExistingActiveVerificationInsteadOfCreatingADuplicate() {
        var records = mock(VerificationRecordRepository.class);
        var oreumId = UUID.randomUUID();
        var existing = VerificationRecord.create("starter", oreumId, Instant.EPOCH);
        when(records.findByUserRefAndOreumIdAndStatusIn(org.mockito.ArgumentMatchers.eq("starter"),
                org.mockito.ArgumentMatchers.eq(oreumId), org.mockito.ArgumentMatchers.any())).thenReturn(List.of(existing));

        var result = new VerificationCreationService(records, mock(VerificationLocationLinkPolicy.class))
                .create("starter", oreumId, Instant.EPOCH);

        assertThat(result.getId()).isEqualTo(existing.getId());
        verify(records, org.mockito.Mockito.never()).save(any());
    }

    @Test
    void returnsTheConcurrentWinnerWhenInsertHitsTheActiveUniquenessGuard() {
        var records = mock(VerificationRecordRepository.class);
        var oreumId = UUID.randomUUID();
        var existing = VerificationRecord.create("starter", oreumId, Instant.EPOCH);
        when(records.findByUserRefAndOreumIdAndStatusIn(org.mockito.ArgumentMatchers.eq("starter"),
                org.mockito.ArgumentMatchers.eq(oreumId), org.mockito.ArgumentMatchers.any()))
                .thenReturn(List.of(), List.of(existing));
        when(records.save(any(VerificationRecord.class)))
                .thenThrow(new org.springframework.dao.DataIntegrityViolationException("duplicate active verification"));

        var result = new VerificationCreationService(records, mock(VerificationLocationLinkPolicy.class))
                .create("starter", oreumId, Instant.EPOCH);

        assertThat(result.getId()).isEqualTo(existing.getId());
    }

    @Test
    void persistsTheAuthorizedLocationChallengeLink() {
        var records = mock(VerificationRecordRepository.class);
        var links = mock(VerificationLocationLinkPolicy.class);
        var oreumId = UUID.randomUUID();
        var challengeId = UUID.randomUUID();
        when(links.requireAttachable("starter", oreumId, challengeId)).thenReturn(challengeId);

        var verification = new VerificationCreationService(records, links)
                .create("starter", oreumId, challengeId, Instant.EPOCH);

        assertThat(verification.getLocationChallengeId()).isEqualTo(challengeId);
    }
}
