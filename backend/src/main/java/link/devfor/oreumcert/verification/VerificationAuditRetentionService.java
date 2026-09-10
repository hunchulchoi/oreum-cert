package link.devfor.oreumcert.verification;

import java.time.Duration;
import java.time.Instant;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class VerificationAuditRetentionService {
    private static final Duration RETENTION = Duration.ofDays(30);

    private final VerificationAuditRecordRepository audits;

    public VerificationAuditRetentionService(VerificationAuditRecordRepository audits) {
        this.audits = audits;
    }

    @Scheduled(cron = "${oreum.audit-retention-purge-cron:0 31 3 * * *}")
    public void purgeScheduled() {
        purge(Instant.now());
    }

    @Transactional
    public long purge(Instant now) {
        return audits.deleteByCreatedAtBefore(now.minus(RETENTION));
    }
}
