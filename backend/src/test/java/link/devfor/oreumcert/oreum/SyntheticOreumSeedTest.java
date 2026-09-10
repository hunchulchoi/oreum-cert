package link.devfor.oreumcert.oreum;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class SyntheticOreumSeedTest {
    @Test
    void seedsExactlyOneHundredSyntheticOreumsWithTenFeaturedCards() throws IOException {
        var migration = Files.readString(Path.of("src/main/resources/db/migration/V2__seed_synthetic_oreums.sql"));

        assertThat(migration).contains("generate_series(1, 100)");
        assertThat(migration).contains("case when n <= 10 then n else null end");
        assertThat(migration).contains("radius_meters, policy_version, active");
    }
}
