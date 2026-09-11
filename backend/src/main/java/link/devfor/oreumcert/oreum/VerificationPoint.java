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
    @Column(precision = 9, scale = 6, columnDefinition = "numeric(9,6)")
    private BigDecimal latitude;
    @Column(precision = 9, scale = 6, columnDefinition = "numeric(9,6)")
    private BigDecimal longitude;
    @Column(name = "radius_meters")
    private int radiusMeters;
    @Column(name = "policy_version")
    private int policyVersion;
    private boolean active;

    protected VerificationPoint() {}

    public VerificationPoint(UUID id, Oreum oreum, String label, BigDecimal latitude, BigDecimal longitude,
                             int radiusMeters, int policyVersion, boolean active) {
        this.id = id;
        this.oreum = oreum;
        this.label = label;
        this.latitude = latitude;
        this.longitude = longitude;
        this.radiusMeters = radiusMeters;
        this.policyVersion = policyVersion;
        this.active = active;
    }

    public static VerificationPoint create(UUID id, Oreum oreum, String label, double latitude,
                                           double longitude, int radiusMeters, int policyVersion) {
        return new VerificationPoint(id, oreum, label, BigDecimal.valueOf(latitude),
                BigDecimal.valueOf(longitude), radiusMeters, policyVersion, true);
    }

    public void deactivate() {
        this.active = false;
    }

    public UUID getId() { return id; }
    public Oreum getOreum() { return oreum; }
    public String getLabel() { return label; }
    public double latitude() { return latitude.doubleValue(); }
    public double longitude() { return longitude.doubleValue(); }
    public BigDecimal getLatitude() { return latitude; }
    public BigDecimal getLongitude() { return longitude; }
    public int getRadiusMeters() { return radiusMeters; }
    public int getPolicyVersion() { return policyVersion; }
    public boolean isActive() { return active; }
}
