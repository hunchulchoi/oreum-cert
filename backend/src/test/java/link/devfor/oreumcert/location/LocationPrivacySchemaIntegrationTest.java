package link.devfor.oreumcert.location;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class LocationPrivacySchemaIntegrationTest {

    @Autowired private JdbcTemplate jdbc;

    @Test
    @DisplayName("위치 챌린지 저장소에는 원본 위도와 경도 컬럼이 없다")
    void doesNotPersistRawCoordinatesInLocationChallengeSchema() {
        var rawCoordinateColumns = jdbc.queryForObject("""
                select count(*)
                from information_schema.columns
                where table_name = 'LOCATION_CHALLENGES'
                  and column_name in ('LATITUDE', 'LONGITUDE')
                """, Integer.class);

        assertThat(rawCoordinateColumns).isZero();
    }
}
