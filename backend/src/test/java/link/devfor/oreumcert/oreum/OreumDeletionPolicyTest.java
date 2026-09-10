package link.devfor.oreumcert.oreum;

import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OreumDeletionPolicyTest {
    private final OreumDeletionPolicy policy = new OreumDeletionPolicy();

    @Test
    @DisplayName("검증 기록이나 챌린지 기록이 없으면 삭제 허용")
    void allowsDeletionWhenNoHistory() {
        UUID oreumId = UUID.randomUUID();
        assertThatCode(() -> policy.validateCanDelete(oreumId, 0, 0))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("검증 기록이 1건이라도 존재하면 409 Conflict 예외 발생")
    void deniesDeletionWhenVerificationsExist() {
        UUID oreumId = UUID.randomUUID();
        assertThatThrownBy(() -> policy.validateCanDelete(oreumId, 1, 0))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(e -> {
                    ResponseStatusException rse = (ResponseStatusException) e;
                    assert rse.getStatusCode() == HttpStatus.CONFLICT;
                })
                .hasMessageContaining("검증 기록이 존재하여 삭제할 수 없습니다");
    }

    @Test
    @DisplayName("위치 챌린지 기록이 1건이라도 존재하면 409 Conflict 예외 발생")
    void deniesDeletionWhenLocationChallengesExist() {
        UUID oreumId = UUID.randomUUID();
        assertThatThrownBy(() -> policy.validateCanDelete(oreumId, 0, 2))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(e -> {
                    ResponseStatusException rse = (ResponseStatusException) e;
                    assert rse.getStatusCode() == HttpStatus.CONFLICT;
                })
                .hasMessageContaining("위치 판정 기록이 존재하여 삭제할 수 없습니다");
    }
}
