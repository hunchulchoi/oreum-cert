package link.devfor.oreumcert.photo;

import java.time.Duration;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class PhotoAccessService {
    private static final Duration LINK_EXPIRY = Duration.ofSeconds(120);
    private final PhotoRecordRepository records;
    private final MinioPrivatePhotoStorage storage;

    public PhotoAccessService(PhotoRecordRepository records, MinioPrivatePhotoStorage storage) {
        this.records = records;
        this.storage = storage;
    }

    public String link(UUID photoId, UUID verificationId, String requestingUser, boolean administrator) {
        var photo = records.findById(photoId).orElseThrow(PhotoAccessDeniedException::new);
        if (!photo.getVerificationId().equals(verificationId) || (!administrator && !photo.getUserRef().equals(requestingUser))) {
            throw new PhotoAccessDeniedException();
        }
        return storage.readUrl(photo.getObjectKey(), LINK_EXPIRY);
    }

    public String thumbnailLink(UUID photoId, UUID verificationId, String requestingUser, boolean administrator) {
        var photo = records.findById(photoId).orElseThrow(PhotoAccessDeniedException::new);
        if (!photo.getVerificationId().equals(verificationId) || (!administrator && !photo.getUserRef().equals(requestingUser))) {
            throw new PhotoAccessDeniedException();
        }
        return storage.readUrl(ThumbnailObjectKey.fromPhotoObjectKey(photo.getObjectKey()), LINK_EXPIRY);
    }
}
