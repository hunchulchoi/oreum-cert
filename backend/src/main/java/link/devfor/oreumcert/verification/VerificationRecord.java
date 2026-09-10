package link.devfor.oreumcert.verification;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "verifications")
public class VerificationRecord {
    @Id private UUID id;
    @Column(name = "user_ref") private String userRef;
    @Column(name = "oreum_id") private UUID oreumId;
    @Column(name = "location_challenge_id") private UUID locationChallengeId;
    @Enumerated(EnumType.STRING) private VerificationStatus status;
    @Column(name = "last_reason") private String lastReason;
    @Column(name = "updated_at") private Instant updatedAt;

    protected VerificationRecord() {}

    public static VerificationRecord create(String userRef, UUID oreumId, Instant createdAt) {
        return create(userRef, oreumId, null, createdAt);
    }

    public static VerificationRecord create(String userRef, UUID oreumId, UUID locationChallengeId, Instant createdAt) {
        var record = new VerificationRecord();
        record.id = UUID.randomUUID();
        record.userRef = userRef;
        record.oreumId = oreumId;
        record.locationChallengeId = locationChallengeId;
        record.status = VerificationStatus.UPLOADED;
        record.updatedAt = createdAt;
        return record;
    }

    public void transitionTo(VerificationStatus target, String reason, Instant changedAt) {
        status = new VerificationStateMachine().transition(status, target, reason);
        lastReason = reason;
        updatedAt = changedAt;
    }

    public VerificationStatus getStatus() { return status; }
    public UUID getId() { return id; }
    public String getUserRef() { return userRef; }
    public String getLastReason() { return lastReason; }
    public UUID getOreumId() { return oreumId; }
    public Instant getUpdatedAt() { return updatedAt; }
    public UUID getLocationChallengeId() { return locationChallengeId; }
}
