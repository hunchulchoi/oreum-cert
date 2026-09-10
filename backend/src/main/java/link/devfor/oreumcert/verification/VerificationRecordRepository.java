package link.devfor.oreumcert.verification;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface VerificationRecordRepository extends JpaRepository<VerificationRecord, UUID> {
    List<VerificationRecord> findByUserRefAndOreumIdAndStatusIn(String userRef, UUID oreumId, Collection<VerificationStatus> statuses);
    List<VerificationRecord> findByUserRefOrderByUpdatedAtDesc(String userRef);
}
