package link.devfor.oreumcert.progress;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import link.devfor.oreumcert.verification.VerificationRecordRepository;
import link.devfor.oreumcert.verification.VerificationStatus;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class BadgeReconciliationServiceTest {
    @Test
    void locksUserAndAppliesOnlyTheBadgeDelta() {
        var jdbc = mock(JdbcTemplate.class);
        var verifications = mock(VerificationRecordRepository.class);
        var approvedOreums = IntStream.range(0, 10).mapToObj(ignored -> UUID.randomUUID()).toList();
        when(verifications.findDistinctOreumIdsByUserRefAndStatus("starter", VerificationStatus.APPROVED)).thenReturn(approvedOreums);
        when(jdbc.queryForObject(startsWith("select user_ref"), eq(String.class), eq("starter"))).thenReturn("starter");
        when(jdbc.queryForList(startsWith("select threshold"), eq(Integer.class), eq("starter"))).thenReturn(List.of(1, 30));

        new BadgeReconciliationService(jdbc, verifications).reconcile("starter", Instant.EPOCH);

        verify(jdbc).update(startsWith("insert into badge_reconciliation_locks"), eq("starter"));
        verify(jdbc).queryForObject(startsWith("select user_ref"), eq(String.class), eq("starter"));
        verify(jdbc).update(startsWith("insert into user_badges"), eq("starter"), eq(10), eq(Instant.EPOCH));
        verify(jdbc).update(startsWith("delete from user_badges"), eq("starter"), eq(30));
    }
}
