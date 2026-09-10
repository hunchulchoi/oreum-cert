package link.devfor.oreumcert.verification;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class VerificationReviewQueueService {
    private final VerificationRecordRepository records;

    public VerificationReviewQueueService(VerificationRecordRepository records) {
        this.records = records;
    }

    public List<Item> items(VerificationStatus status) {
        return records.findByStatusOrderByUpdatedAtAsc(status).stream()
                .map(record -> new Item(record.getId(), record.getUserRef(), record.getOreumId(), record.getStatus(),
                        record.getLastReason(), record.getUpdatedAt()))
                .toList();
    }

    public record Item(UUID verificationId, String userRef, UUID oreumId, VerificationStatus status,
                       String lastReason, Instant updatedAt) {}
}
