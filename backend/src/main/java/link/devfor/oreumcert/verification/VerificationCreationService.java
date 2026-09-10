package link.devfor.oreumcert.verification;

import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class VerificationCreationService {
    private final VerificationRecordRepository records;
    public VerificationCreationService(VerificationRecordRepository records) { this.records = records; }
    public VerificationRecord create(String userRef, UUID oreumId, Instant createdAt) {
        var active = records.findByUserRefAndOreumIdAndStatusIn(userRef, oreumId,
                java.util.List.of(VerificationStatus.UPLOADED, VerificationStatus.PROCESSING, VerificationStatus.REVIEW_PENDING));
        if (!active.isEmpty()) return active.getFirst();
        var record = VerificationRecord.create(userRef, oreumId, createdAt);
        records.save(record);
        return record;
    }
}
