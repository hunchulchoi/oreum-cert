package link.devfor.oreumcert.photo;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

@Entity
@Table(name = "photo_records")
public class PhotoRecord {
    @Id private UUID id;
    @Column(name = "user_ref") private String userRef;
    @Column(name = "verification_id") private UUID verificationId;
    @Column(name = "object_key") private String objectKey;
    @Column(name = "content_type") private String contentType;
    @Column(name = "size_bytes") private long sizeBytes;
    @Column(name = "content_hash", length = 64) private String contentHash;
    @Column(name = "is_cover", nullable = false) private boolean cover;
    @Column(name = "uploaded_at") private Instant uploadedAt;
    @Column(name = "expires_at") private Instant expiresAt;

    protected PhotoRecord() {}

    public static PhotoRecord create(String userRef, UUID verificationId, String objectKey, String contentType, long sizeBytes, Instant uploadedAt) {
        return create(userRef, verificationId, objectKey, contentType, sizeBytes, null, uploadedAt);
    }

    public static PhotoRecord create(String userRef, UUID verificationId, String objectKey, String contentType,
                                     long sizeBytes, String contentHash, Instant uploadedAt) {
        return create(userRef, verificationId, objectKey, contentType, sizeBytes, contentHash, false, uploadedAt);
    }

    public static PhotoRecord create(String userRef, UUID verificationId, String objectKey, String contentType,
                                     long sizeBytes, String contentHash, boolean cover, Instant uploadedAt) {
        var record = new PhotoRecord();
        record.id = UUID.randomUUID(); record.userRef = userRef; record.verificationId = verificationId;
        record.objectKey = objectKey; record.contentType = contentType; record.sizeBytes = sizeBytes;
        record.contentHash = contentHash;
        record.cover = cover;
        record.uploadedAt = uploadedAt; record.expiresAt = uploadedAt.plus(7, ChronoUnit.DAYS);
        return record;
    }
    public Instant getExpiresAt() { return expiresAt; }
    public UUID getId() { return id; }
    public String getUserRef() { return userRef; }
    public UUID getVerificationId() { return verificationId; }
    public String getObjectKey() { return objectKey; }
    public String getContentType() { return contentType; }
    public String getContentHash() { return contentHash; }
    public boolean isCover() { return cover; }
}
