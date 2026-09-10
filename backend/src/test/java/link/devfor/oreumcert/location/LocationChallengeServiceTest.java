package link.devfor.oreumcert.location;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Optional;
import link.devfor.oreumcert.config.OreumProperties;
import link.devfor.oreumcert.oreum.VerificationPointRepository;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class LocationChallengeServiceTest {
    @Test
    void locksTheNonceRowBeforeEvaluatingItsDecision() {
        var challenges = mock(LocationChallengeRepository.class);
        when(challenges.findByNonceHashAndUserRefForUpdate(anyString(), eq("member")))
                .thenReturn(Optional.empty());
        var service = new LocationChallengeService(challenges, mock(VerificationPointRepository.class),
                mock(LocationDecisionPolicy.class), properties());

        assertThatThrownBy(() -> service.evaluate("member", "key", new LocationChallengeService.DecisionRequest(
                "nonce", 33.5, 126.5, 5, Instant.now())))
                .isInstanceOf(ResponseStatusException.class);
        verify(challenges).findByNonceHashAndUserRefForUpdate(anyString(), eq("member"));
    }

    private static OreumProperties properties() {
        return new OreumProperties(true, new OreumProperties.Location(50, 60, 120), null);
    }
}
