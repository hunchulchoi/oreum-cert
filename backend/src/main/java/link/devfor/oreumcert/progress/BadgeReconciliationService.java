package link.devfor.oreumcert.progress;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.HashSet;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BadgeReconciliationService {
    private final JdbcTemplate jdbc;
    private final ProgressService progress;
    private final BadgeReconciliationPolicy reconciliationPolicy = new BadgeReconciliationPolicy();

    public BadgeReconciliationService(JdbcTemplate jdbc, ProgressService progress) {
        this.jdbc = jdbc;
        this.progress = progress;
    }

    @Transactional
    public void reconcile(String userRef, Instant changedAt) {
        jdbc.update("insert into badge_reconciliation_locks (user_ref) values (?) on conflict do nothing", userRef);
        jdbc.queryForObject("select user_ref from badge_reconciliation_locks where user_ref = ? for update", String.class, userRef);
        var desired = new HashSet<>(progress.snapshot(userRef).earnedBadges());
        var current = new HashSet<>(jdbc.queryForList("select threshold from user_badges where user_ref = ?", Integer.class, userRef));
        var change = reconciliationPolicy.reconcile(current, desired);
        for (var threshold : change.grant()) {
            jdbc.update("insert into user_badges (user_ref, threshold, granted_at) values (?, ?, ?) on conflict do nothing",
                    userRef, threshold, OffsetDateTime.ofInstant(changedAt, ZoneOffset.UTC));
        }
        for (var threshold : change.revoke()) {
            jdbc.update("delete from user_badges where user_ref = ? and threshold = ?", userRef, threshold);
        }
    }
}
