package link.devfor.oreumcert.oreum;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "verification_points")
public class VerificationPoint {
    @Id
    private UUID id;
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "oreum_id", nullable = false)
    private Oreum oreum;
    private String label;
    private BigDecimal latitude;
    private BigDecimal longitude;
    @Column(name = "radius_meters")
    private int radiusMeters;
    @Column(name = "policy_version")
    private int policyVersion;
    private boolean active;

    protected VerificationPoint() {}

    public UUID getId() { return id; }
    public Oreum getOreum() { return oreum; }
    public String getLabel() { return label; }
    public double latitude() { return latitude.doubleValue(); }
    public double longitude() { return longitude.doubleValue(); }
    public int getRadiusMeters() { return radiusMeters; }
    public int getPolicyVersion() { return policyVersion; }
}
