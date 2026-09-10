package link.devfor.oreumcert.photo;

import java.time.Instant;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

@Service
public class ExpiredPhotoPurgeService {
    private final PhotoRecordRepository records;
    private final MinioPrivatePhotoStorage storage;

    public ExpiredPhotoPurgeService(PhotoRecordRepository records, MinioPrivatePhotoStorage storage) {
        this.records = records;
        this.storage = storage;
    }

    @Scheduled(cron = "${oreum.photo-retention-purge-cron:0 17 3 * * *}")
    public void purgeScheduled() {
        purge(Instant.now());
    }

    public int purge(Instant now) {
        int count = 0;
        for (var photo : records.findByExpiresAtBefore(now)) {
            try {
                storage.delete(photo.getObjectKey());
                storage.delete(ThumbnailObjectKey.fromPhotoObjectKey(photo.getObjectKey()));
                records.delete(photo);
                count++;
            } catch (RuntimeException ignored) {
                // Retain metadata for the next scheduled cleanup attempt.
            }
        }
        return count;
    }
}
