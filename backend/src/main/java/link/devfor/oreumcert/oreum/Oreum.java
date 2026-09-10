package link.devfor.oreumcert.oreum;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "oreums")
public class Oreum {
    @Id
    private UUID id;
    private String slug;
    private String name;
    private String region;
    private String difficulty;
    private String theme;
    private String summary;
    @Column(name = "altitude_meters")
    private int altitudeMeters;
    @Column(name = "featured_rank")
    private Integer featuredRank;
    private boolean synthetic;
    @Enumerated(EnumType.STRING)
    private OreumStatus status = OreumStatus.ACTIVE;

    protected Oreum() {}

    public Oreum(UUID id, String slug, String name, String region, String difficulty,
                 String theme, String summary, int altitudeMeters, Integer featuredRank,
                 boolean synthetic, OreumStatus status) {
        this.id = id;
        this.slug = slug;
        this.name = name;
        this.region = region;
        this.difficulty = difficulty;
        this.theme = theme;
        this.summary = summary;
        this.altitudeMeters = altitudeMeters;
        this.featuredRank = featuredRank;
        this.synthetic = synthetic;
        this.status = status != null ? status : OreumStatus.ACTIVE;
    }

    public static Oreum create(UUID id, String slug, String name, String region, String difficulty,
                               String theme, String summary, int altitudeMeters, Integer featuredRank,
                               boolean synthetic) {
        return new Oreum(id, slug, name, region, difficulty, theme, summary, altitudeMeters, featuredRank, synthetic, OreumStatus.ACTIVE);
    }

    public void updateMetadata(String name, String region, String difficulty, String theme,
                               String summary, int altitudeMeters, Integer featuredRank) {
        this.name = name;
        this.region = region;
        this.difficulty = difficulty;
        this.theme = theme;
        this.summary = summary;
        this.altitudeMeters = altitudeMeters;
        this.featuredRank = featuredRank;
    }

    public void changeStatus(OreumStatus newStatus) {
        if (newStatus != null) {
            this.status = newStatus;
        }
    }

    public UUID getId() { return id; }
    public String getSlug() { return slug; }
    public String getName() { return name; }
    public String getRegion() { return region; }
    public String getDifficulty() { return difficulty; }
    public String getTheme() { return theme; }
    public String getSummary() { return summary; }
    public int getAltitudeMeters() { return altitudeMeters; }
    public Integer getFeaturedRank() { return featuredRank; }
    public boolean isSynthetic() { return synthetic; }
    public OreumStatus getStatus() { return status; }
}
