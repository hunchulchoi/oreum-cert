package link.devfor.oreumcert.verification;

import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class VerificationUploadAuthorization {
    private final VerificationRecordRepository records;
    public VerificationUploadAuthorization(VerificationRecordRepository records) { this.records = records; }
    public void requireOwnerCanUpload(String userRef, UUID verificationId) {
        var record = records.findById(verificationId).orElseThrow(VerificationUploadDeniedException::new);
        if (!record.getUserRef().equals(userRef) || record.getStatus() != VerificationStatus.UPLOADED) {
            throw new VerificationUploadDeniedException();
        }
    }
}
