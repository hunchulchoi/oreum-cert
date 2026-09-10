package link.devfor.oreumcert.photo;

import java.time.Instant;
import java.io.InputStream;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class PhotoUploadService {
    private final PhotoRecordRepository records;
    private final MinioPrivatePhotoStorage storage;

    public PhotoUploadService(PhotoRecordRepository records, MinioPrivatePhotoStorage storage) {
        this.records = records;
        this.storage = storage;
    }

    public void record(String userRef, UUID verificationId, String objectKey, String contentType, long sizeBytes, Instant uploadedAt) {
        records.save(PhotoRecord.create(userRef, verificationId, objectKey, contentType, sizeBytes, uploadedAt));
    }

    public void upload(String userRef, UUID verificationId, String objectKey, String contentType,
                       long sizeBytes, InputStream stream, Instant uploadedAt) {
        storage.put(objectKey, contentType, sizeBytes, stream);
        record(userRef, verificationId, objectKey, contentType, sizeBytes, uploadedAt);
    }
}
