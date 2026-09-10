package link.devfor.oreumcert.verification;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface VerificationRecordRepository extends JpaRepository<VerificationRecord, UUID> {
    List<VerificationRecord> findByUserRefAndOreumIdAndStatusIn(String userRef, UUID oreumId, Collection<VerificationStatus> statuses);
    List<VerificationRecord> findByUserRefOrderByUpdatedAtDesc(String userRef);
    List<VerificationRecord> findByStatusOrderByUpdatedAtAsc(VerificationStatus status);
    @Query("select distinct verification.oreumId from VerificationRecord verification where verification.userRef = :userRef and verification.status = :status")
    List<UUID> findDistinctOreumIdsByUserRefAndStatus(String userRef, VerificationStatus status);
    long countByOreumId(UUID oreumId);
    long countByUserRefAndStatus(String userRef, VerificationStatus status);
}
