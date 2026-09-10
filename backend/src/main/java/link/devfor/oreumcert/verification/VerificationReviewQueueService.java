package link.devfor.oreumcert.verification;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import link.devfor.oreumcert.location.LocationChallengeRepository;
import link.devfor.oreumcert.location.LocationVerdict;
import link.devfor.oreumcert.photo.PhotoRecordRepository;
import org.springframework.stereotype.Service;

@Service
public class VerificationReviewQueueService {
    private final VerificationRecordRepository records;
    private final LocationChallengeRepository challenges;
    private final PhotoRecordRepository photos;

    public VerificationReviewQueueService(VerificationRecordRepository records, LocationChallengeRepository challenges,
                                          PhotoRecordRepository photos) {
        this.records = records;
        this.challenges = challenges;
        this.photos = photos;
    }

    public List<Item> items(VerificationStatus status) {
        return records.findByStatusOrderByUpdatedAtAsc(status).stream()
                .map(record -> new Item(record.getId(), record.getUserRef(), record.getOreumId(), record.getStatus(),
                        record.getLastReason(), record.getUpdatedAt(), location(record.getLocationChallengeId()), duplicatePhoto(record.getId())))
                .toList();
    }

    private LocationSummary location(UUID challengeId) {
        if (challengeId == null) return null;
        return challenges.findById(challengeId).map(challenge -> new LocationSummary(challenge.getVerdict(),
                challenge.getReasonCode(), challenge.getDistanceBucketMeters(), challenge.getAccuracyBucketMeters(),
                challenge.getMeasuredAgeSeconds(), challenge.getPolicyVersion())).orElse(null);
    }

    private DuplicatePhotoSummary duplicatePhoto(UUID verificationId) {
        long matches = photos.findByVerificationIdOrderByUploadedAtAsc(verificationId).stream()
                .map(photo -> photo.getContentHash())
                .filter(hash -> hash != null)
                .distinct()
                .mapToLong(hash -> photos.countByContentHashAndVerificationIdNot(hash, verificationId))
                .sum();
        return new DuplicatePhotoSummary(matches > 0, matches);
    }

    public record Item(UUID verificationId, String userRef, UUID oreumId, VerificationStatus status,
                       String lastReason, Instant updatedAt, LocationSummary location, DuplicatePhotoSummary duplicatePhoto) {}
    public record LocationSummary(LocationVerdict verdict, String reasonCode, Integer distanceBucketMeters,
                                  Integer accuracyBucketMeters, Long measuredAgeSeconds, Integer policyVersion) {}
    public record DuplicatePhotoSummary(boolean detected, long matchedPhotoCount) {}
}
