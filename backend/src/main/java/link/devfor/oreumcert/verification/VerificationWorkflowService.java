package link.devfor.oreumcert.verification;

import java.time.Instant;
import java.util.UUID;
import link.devfor.oreumcert.progress.BadgeReconciliationService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

@Service
public class VerificationWorkflowService {
    private final VerificationRecordRepository verifications;
    private final VerificationAuditRecordRepository audits;
    private final BadgeReconciliationService badges;
    public VerificationWorkflowService(VerificationRecordRepository verifications, VerificationAuditRecordRepository audits,
                                       BadgeReconciliationService badges) {
        this.verifications = verifications; this.audits = audits; this.badges = badges;
    }
    @Transactional
    public VerificationRecord transition(UUID verificationId, VerificationStatus target, String actorRef, String reason, Instant changedAt) {
        var record = verifications.findById(verificationId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "인증 기록을 찾을 수 없습니다."));
        var previous = record.getStatus();
        record.transitionTo(target, reason, changedAt);
        verifications.save(record);
        audits.save(VerificationAuditRecord.create(verificationId, previous, target, actorRef, reason, changedAt));
        badges.reconcile(record.getUserRef(), changedAt);
        return record;
    }
}
