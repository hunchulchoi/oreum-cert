package link.devfor.oreumcert.oreum;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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

    protected Oreum() {}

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
}
