package link.devfor.oreumcert.photo;

import java.time.Instant;
import java.io.InputStream;
import java.util.UUID;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class PhotoUploadService {
    private final PhotoRecordRepository records;
    private final MinioPrivatePhotoStorage storage;

    public PhotoUploadService(PhotoRecordRepository records, MinioPrivatePhotoStorage storage) {
        this.records = records;
        this.storage = storage;
    }

    public PhotoRecord record(String userRef, UUID verificationId, String objectKey, String contentType, long sizeBytes, Instant uploadedAt) {
        return record(userRef, verificationId, objectKey, contentType, sizeBytes, null, uploadedAt);
    }

    public PhotoRecord record(String userRef, UUID verificationId, String objectKey, String contentType,
                              long sizeBytes, String contentHash, Instant uploadedAt) {
        var photo = PhotoRecord.create(userRef, verificationId, objectKey, contentType, sizeBytes, contentHash, uploadedAt);
        records.save(photo);
        return photo;
    }

    public int existingBatchCountIfEquivalent(UUID verificationId, List<String> requestedContentHashes) {
        var existing = records.findByVerificationIdOrderByUploadedAtAsc(verificationId);
        if (existing.isEmpty()) return 0;
        if (existing.stream().anyMatch(photo -> photo.getContentHash() == null)) {
            throw new PhotoUploadConflictException();
        }
        var existingHashes = existing.stream().map(PhotoRecord::getContentHash).sorted().toList();
        var requestedHashes = requestedContentHashes.stream().sorted().toList();
        if (!existingHashes.equals(requestedHashes)) {
            throw new PhotoUploadConflictException();
        }
        return existing.size();
    }

    public void upload(String userRef, UUID verificationId, String objectKey, String contentType,
                       long sizeBytes, InputStream stream, Instant uploadedAt) {
        storage.put(objectKey, contentType, sizeBytes, stream);
        record(userRef, verificationId, objectKey, contentType, sizeBytes, uploadedAt);
    }

    public void uploadChecked(String userRef, UUID verificationId, String objectKey, String contentType,
                              long sizeBytes, long pixels, InputStream stream, Instant uploadedAt) {
        var violations = new PhotoUploadPolicy().validate(1, 1, contentType, sizeBytes, pixels);
        if (!violations.isEmpty()) throw new IllegalArgumentException(String.join(" ", violations));
        upload(userRef, verificationId, objectKey, contentType, sizeBytes, stream, uploadedAt);
    }

    public void uploadBatch(String userRef, UUID verificationId, List<Upload> uploads, int coverIndex, Instant uploadedAt) {
        if (coverIndex < 1 || coverIndex > uploads.size()) throw new IllegalArgumentException("대표 사진은 정확히 1장이어야 합니다.");
        var policy = new PhotoUploadPolicy();
        for (int index = 0; index < uploads.size(); index++) {
            var upload = uploads.get(index);
            var violations = policy.validate(uploads.size(), 1, upload.contentType(), upload.sizeBytes(), upload.pixels());
            if (!violations.isEmpty()) throw new IllegalArgumentException(String.join(" ", violations));
        }
        var attemptedObjectKeys = new java.util.ArrayList<String>();
        var persistedRecords = new java.util.ArrayList<PhotoRecord>();
        try {
            for (int index = 0; index < uploads.size(); index++) {
                var upload = uploads.get(index);
                attemptedObjectKeys.add(upload.objectKey());
                storage.put(upload.objectKey(), upload.contentType(), upload.sizeBytes(), upload.stream());
                if (upload.thumbnail() != null) {
                    attemptedObjectKeys.add(upload.thumbnail().objectKey());
                    storage.put(upload.thumbnail().objectKey(), "image/png", upload.thumbnail().bytes().length,
                            new java.io.ByteArrayInputStream(upload.thumbnail().bytes()));
                }
                persistedRecords.add(record(userRef, verificationId, upload.objectKey(), upload.contentType(), upload.sizeBytes(),
                        upload.contentHash(), index + 1 == coverIndex, uploadedAt));
            }
        } catch (RuntimeException exception) {
            for (var objectKey : attemptedObjectKeys) {
                try { storage.delete(objectKey); } catch (RuntimeException ignored) { }
            }
            for (var photo : persistedRecords) {
                try { records.delete(photo); } catch (RuntimeException ignored) { }
            }
            throw exception;
        }
    }

    private PhotoRecord record(String userRef, UUID verificationId, String objectKey, String contentType,
                                long sizeBytes, String contentHash, boolean cover, Instant uploadedAt) {
        var photo = PhotoRecord.create(userRef, verificationId, objectKey, contentType, sizeBytes, contentHash, cover, uploadedAt);
        records.save(photo);
        return photo;
    }

    public record Upload(String objectKey, String contentType, long sizeBytes, long pixels, InputStream stream,
                         Thumbnail thumbnail, String contentHash) {
        public Upload(String objectKey, String contentType, long sizeBytes, long pixels, InputStream stream, Thumbnail thumbnail) {
            this(objectKey, contentType, sizeBytes, pixels, stream, thumbnail, null);
        }
        public Upload(String objectKey, String contentType, long sizeBytes, long pixels, InputStream stream) {
            this(objectKey, contentType, sizeBytes, pixels, stream, null, null);
        }
    }

    public record Thumbnail(String objectKey, byte[] bytes) {}
}
