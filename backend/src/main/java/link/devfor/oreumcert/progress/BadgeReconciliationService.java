package link.devfor.oreumcert.progress;

import java.time.Instant;
import java.util.HashSet;
import link.devfor.oreumcert.verification.VerificationRecordRepository;
import link.devfor.oreumcert.verification.VerificationStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BadgeReconciliationService {
    private final JdbcTemplate jdbc;
    private final VerificationRecordRepository verifications;
    private final ProgressPolicy progressPolicy = new ProgressPolicy();
    private final BadgePolicy badgePolicy = new BadgePolicy();
    private final BadgeReconciliationPolicy reconciliationPolicy = new BadgeReconciliationPolicy();

    public BadgeReconciliationService(JdbcTemplate jdbc, VerificationRecordRepository verifications) {
        this.jdbc = jdbc;
        this.verifications = verifications;
    }

    @Transactional
    public void reconcile(String userRef, Instant changedAt) {
        jdbc.update("insert into badge_reconciliation_locks (user_ref) values (?) on conflict do nothing", userRef);
        jdbc.queryForObject("select user_ref from badge_reconciliation_locks where user_ref = ? for update", String.class, userRef);
        var approved = verifications.findDistinctOreumIdsByUserRefAndStatus(userRef, VerificationStatus.APPROVED);
        var desired = new HashSet<>(badgePolicy.earnedFor(progressPolicy.fromApprovedOreums(approved).approvedOreums()));
        var current = new HashSet<>(jdbc.queryForList("select threshold from user_badges where user_ref = ?", Integer.class, userRef));
        var change = reconciliationPolicy.reconcile(current, desired);
        for (var threshold : change.grant()) {
            jdbc.update("insert into user_badges (user_ref, threshold, granted_at) values (?, ?, ?) on conflict do nothing", userRef, threshold, changedAt);
        }
        for (var threshold : change.revoke()) {
            jdbc.update("delete from user_badges where user_ref = ? and threshold = ?", userRef, threshold);
        }
    }
}
