package link.devfor.oreumcert.verification;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import link.devfor.oreumcert.location.LocationChallengeRepository;
import link.devfor.oreumcert.location.LocationVerdict;
import org.springframework.stereotype.Service;

@Service
public class VerificationReviewQueueService {
    private final VerificationRecordRepository records;
    private final LocationChallengeRepository challenges;

    public VerificationReviewQueueService(VerificationRecordRepository records, LocationChallengeRepository challenges) {
        this.records = records;
        this.challenges = challenges;
    }

    public List<Item> items(VerificationStatus status) {
        return records.findByStatusOrderByUpdatedAtAsc(status).stream()
                .map(record -> new Item(record.getId(), record.getUserRef(), record.getOreumId(), record.getStatus(),
                        record.getLastReason(), record.getUpdatedAt(), location(record.getLocationChallengeId())))
                .toList();
    }

    private LocationSummary location(UUID challengeId) {
        if (challengeId == null) return null;
        return challenges.findById(challengeId).map(challenge -> new LocationSummary(challenge.getVerdict(),
                challenge.getReasonCode(), challenge.getDistanceBucketMeters(), challenge.getAccuracyBucketMeters(),
                challenge.getMeasuredAgeSeconds(), challenge.getPolicyVersion())).orElse(null);
    }

    public record Item(UUID verificationId, String userRef, UUID oreumId, VerificationStatus status,
                       String lastReason, Instant updatedAt, LocationSummary location) {}
    public record LocationSummary(LocationVerdict verdict, String reasonCode, Integer distanceBucketMeters,
                                  Integer accuracyBucketMeters, Long measuredAgeSeconds, Integer policyVersion) {}
}
