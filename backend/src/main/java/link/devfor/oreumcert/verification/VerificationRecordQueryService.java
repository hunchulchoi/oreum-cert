package link.devfor.oreumcert.verification;

import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class VerificationRecordQueryService {
    private final VerificationRecordRepository records;
    public VerificationRecordQueryService(VerificationRecordRepository records) { this.records = records; }
    public List<Summary> mine(String userRef) {
        return records.findByUserRefOrderByUpdatedAtDesc(userRef).stream()
                .map(record -> new Summary(record.getId(), record.getStatus(), record.getLastReason()))
                .toList();
    }
    public record Summary(java.util.UUID verificationId, VerificationStatus status, String reason) {}
}
