package link.devfor.oreumcert.progress;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class BadgeReconciliationServiceTest {
    @Test
    void locksUserAndAppliesOnlyTheBadgeDelta() {
        var jdbc = mock(JdbcTemplate.class);
        var progress = mock(ProgressService.class);
        when(progress.snapshot("starter")).thenReturn(new ProgressService.Snapshot(10, 100, List.of(1, 10)));
        when(jdbc.queryForObject(startsWith("select user_ref"), eq(String.class), eq("starter"))).thenReturn("starter");
        when(jdbc.queryForList(startsWith("select threshold"), eq(Integer.class), eq("starter"))).thenReturn(List.of(1, 30));

        new BadgeReconciliationService(jdbc, progress).reconcile("starter", Instant.EPOCH);

        verify(jdbc).update(startsWith("insert into badge_reconciliation_locks"), eq("starter"));
        verify(jdbc).queryForObject(startsWith("select user_ref"), eq(String.class), eq("starter"));
        verify(jdbc).update(startsWith("insert into user_badges"), eq("starter"), eq(10),
                eq(OffsetDateTime.ofInstant(Instant.EPOCH, ZoneOffset.UTC)));
        verify(jdbc).update(startsWith("delete from user_badges"), eq("starter"), eq(30));
    }
}
