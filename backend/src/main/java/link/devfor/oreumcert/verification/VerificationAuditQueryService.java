package link.devfor.oreumcert.verification;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class VerificationAuditQueryService {
    private final VerificationAuditRecordRepository audits;

    public VerificationAuditQueryService(VerificationAuditRecordRepository audits) {
        this.audits = audits;
    }

    public List<Entry> entries(UUID verificationId) {
        return audits.findByVerificationIdOrderByCreatedAtAsc(verificationId).stream()
                .map(audit -> new Entry(audit.getFromStatus(), audit.getToStatus(), audit.getActorRef(),
                        audit.getReason(), audit.getCreatedAt()))
                .toList();
    }

    public record Entry(VerificationStatus fromStatus, VerificationStatus toStatus, String actorRef,
                        String reason, Instant createdAt) {}
}
