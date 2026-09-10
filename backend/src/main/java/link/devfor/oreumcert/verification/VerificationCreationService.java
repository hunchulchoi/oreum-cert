package link.devfor.oreumcert.verification;

import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class VerificationCreationService {
    private final VerificationRecordRepository records;
    private final VerificationLocationLinkPolicy locationLinks;
    public VerificationCreationService(VerificationRecordRepository records, VerificationLocationLinkPolicy locationLinks) {
        this.records = records;
        this.locationLinks = locationLinks;
    }
    public VerificationRecord create(String userRef, UUID oreumId, Instant createdAt) {
        return create(userRef, oreumId, null, createdAt);
    }
    public VerificationRecord create(String userRef, UUID oreumId, UUID locationChallengeId, Instant createdAt) {
        var active = records.findByUserRefAndOreumIdAndStatusIn(userRef, oreumId,
                java.util.List.of(VerificationStatus.UPLOADED, VerificationStatus.PROCESSING, VerificationStatus.REVIEW_PENDING));
        if (!active.isEmpty()) return active.getFirst();
        var record = VerificationRecord.create(userRef, oreumId,
                locationLinks.requireAttachable(userRef, oreumId, locationChallengeId), createdAt);
        records.save(record);
        return record;
    }
}
