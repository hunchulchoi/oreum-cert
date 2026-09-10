package link.devfor.oreumcert.member;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "members")
public class Member {
    @Id
    @Column(name = "user_ref", length = 100, nullable = false)
    private String userRef;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 30, nullable = false)
    private MemberStatus status = MemberStatus.ACTIVE;

    @Column(name = "suspension_reason")
    private String suspensionReason;

    @Column(name = "suspended_at")
    private Instant suspendedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    protected Member() {}

    public Member(String userRef, MemberStatus status, String suspensionReason, Instant now) {
        this.userRef = userRef;
        this.status = status;
        this.suspensionReason = suspensionReason;
        this.createdAt = now;
        this.updatedAt = now;
        if (status == MemberStatus.SUSPENDED) {
            this.suspendedAt = now;
        }
    }

    public static Member active(String userRef, Instant now) {
        return new Member(userRef, MemberStatus.ACTIVE, null, now);
    }

    public static Member suspended(String userRef, String reason, Instant now) {
        return new Member(userRef, MemberStatus.SUSPENDED, reason, now);
    }

    public void suspend(String reason, Instant now) {
        this.status = MemberStatus.SUSPENDED;
        this.suspensionReason = reason;
        this.suspendedAt = now;
        this.updatedAt = now;
    }

    public void activate(Instant now) {
        this.status = MemberStatus.ACTIVE;
        this.suspensionReason = null;
        this.suspendedAt = null;
        this.updatedAt = now;
    }

    public boolean isSuspended() {
        return status == MemberStatus.SUSPENDED;
    }

    public String getUserRef() {
        return userRef;
    }

    public MemberStatus getStatus() {
        return status;
    }

    public String getSuspensionReason() {
        return suspensionReason;
    }

    public Instant getSuspendedAt() {
        return suspendedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
