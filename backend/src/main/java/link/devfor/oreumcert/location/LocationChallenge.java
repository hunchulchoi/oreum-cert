package link.devfor.oreumcert.location;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "location_challenges")
public class LocationChallenge {
    @Id
    private UUID id;
    @Column(name = "user_ref")
    private String userRef;
    @Column(name = "oreum_id")
    private UUID oreumId;
    @Column(name = "verification_point_id")
    private UUID verificationPointId;
    @Column(name = "nonce_hash")
    private String nonceHash;
    @Column(name = "expires_at")
    private Instant expiresAt;
    @Column(name = "consumed_at")
    private Instant consumedAt;
    @Column(name = "idempotency_key")
    private String idempotencyKey;
    @Enumerated(EnumType.STRING)
    private LocationVerdict verdict;
    @Column(name = "reason_code")
    private String reasonCode;
    @Column(name = "distance_bucket_meters")
    private Integer distanceBucketMeters;
    @Column(name = "accuracy_bucket_meters")
    private Integer accuracyBucketMeters;
    @Column(name = "measured_age_seconds")
    private Long measuredAgeSeconds;
    @Column(name = "policy_version")
    private Integer policyVersion;
    @Version
    private long version;

    protected LocationChallenge() {}

    public static LocationChallenge issue(String userRef, UUID oreumId, UUID pointId, String nonceHash, Instant expiresAt) {
        var challenge = new LocationChallenge();
        challenge.id = UUID.randomUUID();
        challenge.userRef = userRef;
        challenge.oreumId = oreumId;
        challenge.verificationPointId = pointId;
        challenge.nonceHash = nonceHash;
        challenge.expiresAt = expiresAt;
        return challenge;
    }

    public void consume(String idempotencyKey, LocationDecision decision, Instant now, int policyVersion) {
        this.idempotencyKey = idempotencyKey;
        this.verdict = decision.verdict();
        this.reasonCode = decision.reasonCode();
        this.distanceBucketMeters = decision.distanceBucketMeters();
        this.accuracyBucketMeters = decision.accuracyBucketMeters();
        this.measuredAgeSeconds = decision.measuredAgeSeconds();
        this.policyVersion = policyVersion;
        this.consumedAt = now;
    }

    public UUID getId() { return id; }
    public String getUserRef() { return userRef; }
    public UUID getOreumId() { return oreumId; }
    public UUID getVerificationPointId() { return verificationPointId; }
    public String getNonceHash() { return nonceHash; }
    public Instant getExpiresAt() { return expiresAt; }
    public Instant getConsumedAt() { return consumedAt; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public LocationVerdict getVerdict() { return verdict; }
    public String getReasonCode() { return reasonCode; }
    public Integer getDistanceBucketMeters() { return distanceBucketMeters; }
    public Integer getAccuracyBucketMeters() { return accuracyBucketMeters; }
    public Long getMeasuredAgeSeconds() { return measuredAgeSeconds; }
    public Integer getPolicyVersion() { return policyVersion; }
}
