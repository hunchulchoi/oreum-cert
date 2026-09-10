package link.devfor.oreumcert.photo;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PhotoRecordRepository extends JpaRepository<PhotoRecord, UUID> {
    List<PhotoRecord> findByExpiresAtBefore(Instant instant);
    List<PhotoRecord> findByVerificationIdOrderByUploadedAtAsc(UUID verificationId);
    long countByContentHashAndVerificationIdNot(String contentHash, UUID verificationId);
}
