package link.devfor.oreumcert.photo;

import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class VerificationPhotoReviewService {
    private final PhotoRecordRepository records;
    private final PhotoAccessService access;

    public VerificationPhotoReviewService(PhotoRecordRepository records, PhotoAccessService access) {
        this.records = records;
        this.access = access;
    }

    public List<Item> items(UUID verificationId) {
        return records.findByVerificationIdOrderByUploadedAtAsc(verificationId).stream()
                .map(photo -> new Item(photo.getId(), photo.getContentType(),
                        access.thumbnailLink(photo.getId(), verificationId, "admin", true)))
                .toList();
    }

    public record Item(UUID photoId, String contentType, String thumbnailUrl) {}
}
