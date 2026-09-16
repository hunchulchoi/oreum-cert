package link.devfor.oreumcert.member;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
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

    @Enumerated(EnumType.STRING)
    @Column(name = "role", length = 30, nullable = false)
    private MemberRole role = MemberRole.MEMBER;

    @Column(name = "display_name", length = 100)
    private String displayName;

    @Column(name = "avatar_object_key", length = 255)
    private String avatarObjectKey;

    @Column(name = "avatar_content_type", length = 50)
    private String avatarContentType;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    @Column(name = "suspension_reason")
    private String suspensionReason;

    @Column(name = "suspended_at")
    private Instant suspendedAt;

    @Column(name = "withdrawn_at")
    private Instant withdrawnAt;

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

    public static Member administrator(String userRef, Instant now) {
        var member = active(userRef, now);
        member.role = MemberRole.ADMIN;
        return member;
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

    public void updateDisplayName(String displayName, Instant now) {
        this.displayName = displayName;
        this.updatedAt = now;
    }

    public void updateAvatar(String objectKey, String contentType, Instant now) {
        this.avatarObjectKey = objectKey;
        this.avatarContentType = contentType;
        this.updatedAt = now;
    }

    public void clearAvatar(Instant now) {
        this.avatarObjectKey = null;
        this.avatarContentType = null;
        this.updatedAt = now;
    }

    public boolean hasAvatar() {
        return avatarObjectKey != null && !avatarObjectKey.isBlank();
    }

    public void withdraw(Instant now) {
        this.status = MemberStatus.WITHDRAWN;
        this.withdrawnAt = now;
        this.updatedAt = now;
    }

    public boolean isSuspended() {
        return status == MemberStatus.SUSPENDED;
    }

    public boolean isWithdrawn() { return status == MemberStatus.WITHDRAWN; }

    public String getUserRef() {
        return userRef;
    }

    public MemberStatus getStatus() {
        return status;
    }

    public MemberRole getRole() { return role; }
    public String getDisplayName() { return displayName; }
    public String getAvatarObjectKey() { return avatarObjectKey; }
    public String getAvatarContentType() { return avatarContentType; }
    public Instant getWithdrawnAt() { return withdrawnAt; }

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
