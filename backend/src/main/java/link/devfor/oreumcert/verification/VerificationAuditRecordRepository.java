package link.devfor.oreumcert.verification;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface VerificationAuditRecordRepository extends JpaRepository<VerificationAuditRecord, UUID> {
    List<VerificationAuditRecord> findByVerificationIdOrderByCreatedAtAsc(UUID verificationId);
    long deleteByCreatedAtBefore(Instant cutoff);
}
