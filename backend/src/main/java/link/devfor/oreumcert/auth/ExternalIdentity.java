package link.devfor.oreumcert.auth;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "external_identities", uniqueConstraints = @UniqueConstraint(
        name = "uq_external_identity_provider_subject", columnNames = {"provider", "provider_subject"}))
public class ExternalIdentity {
    @Id private UUID id;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 20) private AuthProvider provider;
    @Column(name = "provider_subject", nullable = false, length = 255) private String providerSubject;
    @Column(name = "user_ref", nullable = false, length = 100) private String userRef;
    @Column(name = "created_at", nullable = false) private Instant createdAt;

    protected ExternalIdentity() {}

    public static ExternalIdentity link(AuthProvider provider, String providerSubject, String userRef, Instant now) {
        var identity = new ExternalIdentity();
        identity.id = UUID.randomUUID();
        identity.provider = provider; identity.providerSubject = providerSubject;
        identity.userRef = userRef; identity.createdAt = now;
        return identity;
    }

    public AuthProvider getProvider() { return provider; }
    public String getProviderSubject() { return providerSubject; }
    public String getUserRef() { return userRef; }
}
