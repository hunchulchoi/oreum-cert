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
@Table(name = "verification_audit_records")
public class VerificationAuditRecord {
    @Id private UUID id;
    @Column(name = "verification_id") private UUID verificationId;
    @Enumerated(EnumType.STRING) @Column(name = "from_status") private VerificationStatus fromStatus;
    @Enumerated(EnumType.STRING) @Column(name = "to_status") private VerificationStatus toStatus;
    @Column(name = "actor_ref") private String actorRef;
    private String reason;
    @Column(name = "created_at") private Instant createdAt;
    protected VerificationAuditRecord() {}
    public static VerificationAuditRecord create(UUID verificationId, VerificationStatus fromStatus, VerificationStatus toStatus,
                                                  String actorRef, String reason, Instant createdAt) {
        var record = new VerificationAuditRecord();
        record.id = UUID.randomUUID(); record.verificationId = verificationId; record.fromStatus = fromStatus;
        record.toStatus = toStatus; record.actorRef = actorRef; record.reason = reason; record.createdAt = createdAt;
        return record;
    }
    public VerificationStatus getFromStatus() { return fromStatus; }
    public VerificationStatus getToStatus() { return toStatus; }
    public String getActorRef() { return actorRef; }
    public String getReason() { return reason; }
    public Instant getCreatedAt() { return createdAt; }
}
