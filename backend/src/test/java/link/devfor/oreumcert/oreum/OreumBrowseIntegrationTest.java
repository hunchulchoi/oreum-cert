package link.devfor.oreumcert.oreum;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class OreumBrowseIntegrationTest {
    @Autowired private MockMvc mockMvc;
    @Autowired private OreumRepository oreums;
    @Autowired private VerificationPointRepository verificationPoints;

    private Oreum featured;

    @BeforeEach
    void setUp() {
        verificationPoints.deleteAll();
        oreums.deleteAll();

        featured = save("새별결", "제주시 동부", "쉬움", "숲길", "첫 대표 카드", 1);
        var second = save("노을물결", "서귀포시 서부", "도전", "노을", "두 번째 대표 카드", 2);
        save("가상 오름 011", "제주시 동부", "보통", "전망", "검색용 합성 데이터", 1001);
        verificationPoints.save(VerificationPoint.create(UUID.randomUUID(), featured, "대표 인증지점",
                33.5001, 126.5001, 100, 1));
        verificationPoints.save(VerificationPoint.create(UUID.randomUUID(), second, "두 번째 인증지점",
                33.5101, 126.5101, 100, 1));
    }

    @Test
    void searchesWithCombinedFiltersAndKeepsFeaturedOrdering() throws Exception {
        mockMvc.perform(get("/api/v1/oreums")
                        .param("query", "새별")
                        .param("region", "제주시 동부")
                        .param("difficulty", "쉬움")
                        .param("theme", "숲길"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(1))
                .andExpect(jsonPath("$.items[0].id").value(featured.getId().toString()))
                .andExpect(jsonPath("$.items[0].synthetic").value(true));

        mockMvc.perform(get("/api/v1/oreums").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].name").value("새별결"))
                .andExpect(jsonPath("$.items[1].name").value("노을물결"));
    }

    @Test
    void returnsAnEmptyPageForNoMatchAndPublicDetailForActiveOreum() throws Exception {
        mockMvc.perform(get("/api/v1/oreums").param("query", "일치하지 않는 검색어"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(0))
                .andExpect(jsonPath("$.items").isEmpty());

        mockMvc.perform(get("/api/v1/oreums/{oreumId}", featured.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.oreum.id").value(featured.getId().toString()))
                .andExpect(jsonPath("$.verificationPolicy.radiusMeters").value(100))
                .andExpect(jsonPath("$.mapLocation.latitude").value(33.5001))
                .andExpect(jsonPath("$.mapLocation.longitude").value(126.5001));
    }

    private Oreum save(String name, String region, String difficulty, String theme, String summary, int rank) {
        var oreum = Oreum.create(UUID.randomUUID(), "test-" + UUID.randomUUID(), name, region, difficulty,
                theme, summary, 150, rank, true);
        return oreums.save(oreum);
    }
}
