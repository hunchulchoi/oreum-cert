package link.devfor.oreumcert.verification;

import java.util.UUID;
import link.devfor.oreumcert.location.LocationChallengeRepository;
import link.devfor.oreumcert.location.LocationVerdict;
import org.springframework.stereotype.Service;

@Service
public class VerificationUploadAuthorization {
    private final VerificationRecordRepository records;
    private final LocationChallengeRepository challenges;

    public VerificationUploadAuthorization(VerificationRecordRepository records, LocationChallengeRepository challenges) {
        this.records = records;
        this.challenges = challenges;
    }

    public void requireOwnerCanUpload(String userRef, UUID verificationId) {
        var record = records.findById(verificationId).orElseThrow(VerificationUploadDeniedException::new);
        boolean canCheckRetry = record.getStatus() == VerificationStatus.UPLOADED
                || record.getStatus() == VerificationStatus.REVIEW_PENDING;
        if (!record.getUserRef().equals(userRef) || !canCheckRetry) {
            throw new VerificationUploadDeniedException();
        }
        if (record.getLocationChallengeId() != null && challenges.findById(record.getLocationChallengeId())
                .map(challenge -> challenge.getVerdict() == LocationVerdict.OUT_OF_RANGE)
                .orElse(true)) {
            throw new VerificationUploadDeniedException();
        }
    }
}
