package link.devfor.oreumcert.verification;

import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class VerificationUploadAuthorization {
    private final VerificationRecordRepository records;
    public VerificationUploadAuthorization(VerificationRecordRepository records) { this.records = records; }
    public void requireOwnerCanUpload(String userRef, UUID verificationId) {
        var record = records.findById(verificationId).orElseThrow(VerificationUploadDeniedException::new);
        boolean canCheckRetry = record.getStatus() == VerificationStatus.UPLOADED
                || record.getStatus() == VerificationStatus.REVIEW_PENDING;
        if (!record.getUserRef().equals(userRef) || !canCheckRetry) {
            throw new VerificationUploadDeniedException();
        }
    }
}
