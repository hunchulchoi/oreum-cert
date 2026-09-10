package link.devfor.oreumcert.verification;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface VerificationAuditRecordRepository extends JpaRepository<VerificationAuditRecord, UUID> {}
