package link.devfor.oreumcert.verification;

import java.util.List;
import java.util.UUID;
import link.devfor.oreumcert.location.LocationChallengeRepository;
import link.devfor.oreumcert.location.LocationVerdict;
import link.devfor.oreumcert.photo.PhotoRecordRepository;
import org.springframework.stereotype.Service;

@Service
public class VerificationRecordQueryService {
    private final VerificationRecordRepository records;
    private final LocationChallengeRepository challenges;
    private final PhotoRecordRepository photos;

    public VerificationRecordQueryService(VerificationRecordRepository records, LocationChallengeRepository challenges,
                                          PhotoRecordRepository photos) {
        this.records = records;
        this.challenges = challenges;
        this.photos = photos;
    }
    public List<Summary> mine(String userRef) {
        return records.findByUserRefOrderByUpdatedAtDesc(userRef).stream()
                .map(record -> new Summary(record.getId(), record.getOreumId(), record.getStatus(), record.getLastReason(),
                        record.getUpdatedAt(), location(record.getLocationChallengeId()), album(record.getId())))
                .toList();
    }

    private LocationSummary location(UUID challengeId) {
        if (challengeId == null) return null;
        return challenges.findById(challengeId)
                .map(challenge -> new LocationSummary(challenge.getVerdict(), challenge.getReasonCode(),
                        challenge.getDistanceBucketMeters(), challenge.getAccuracyBucketMeters(),
                        challenge.getMeasuredAgeSeconds(), challenge.getPolicyVersion()))
                .orElse(null);
    }

    private Album album(UUID verificationId) {
        var entries = photos.findByVerificationIdOrderByUploadedAtAsc(verificationId).stream()
                .map(photo -> new Photo(photo.getId(), photo.isCover(), photo.getContentType()))
                .toList();
        return new Album(entries);
    }

    public record Summary(UUID verificationId, UUID oreumId, VerificationStatus status, String reason,
                          java.time.Instant updatedAt, LocationSummary location, Album album) {}
    public record LocationSummary(LocationVerdict verdict, String reasonCode, Integer distanceBucketMeters,
                                  Integer accuracyBucketMeters, Long measuredAgeSeconds, Integer policyVersion) {}
    public record Album(List<Photo> photos) {}
    public record Photo(UUID photoId, boolean cover, String contentType) {}
}
