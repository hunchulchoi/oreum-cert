package link.devfor.oreumcert.location;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.UUID;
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

    @Test
    void returnsTheStoredDecisionOnlyForTheOriginalIdempotencyKeyAndRejectsReuseWithAnotherKey() {
        var challenges = mock(LocationChallengeRepository.class);
        var challenge = LocationChallenge.issue("member", UUID.randomUUID(), UUID.randomUUID(), sha256("nonce"), Instant.MAX);
        var stored = new LocationDecision(LocationVerdict.QUALIFIED, "WITHIN_POLICY", 20, 10, 3);
        challenge.consume("attempt-1", stored, Instant.EPOCH, 1);
        when(challenges.findByNonceHashAndUserRefForUpdate(sha256("nonce"), "member"))
                .thenReturn(Optional.of(challenge));
        var service = new LocationChallengeService(challenges, mock(VerificationPointRepository.class),
                mock(LocationDecisionPolicy.class), properties());
        var request = new LocationChallengeService.DecisionRequest("nonce", 33.5, 126.5, 5, Instant.now());

        assertThat(service.evaluate("member", "attempt-1", request)).isEqualTo(stored);
        assertThatThrownBy(() -> service.evaluate("member", "attempt-2", request))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(error -> assertThat(((ResponseStatusException) error).getStatusCode().value()).isEqualTo(409));
    }

    @Test
    void rejectsAnExpiredNonceBeforeEvaluatingCoordinates() {
        var challenges = mock(LocationChallengeRepository.class);
        var challenge = LocationChallenge.issue("member", UUID.randomUUID(), UUID.randomUUID(), sha256("expired"), Instant.EPOCH);
        when(challenges.findByNonceHashAndUserRefForUpdate(sha256("expired"), "member"))
                .thenReturn(Optional.of(challenge));
        var service = new LocationChallengeService(challenges, mock(VerificationPointRepository.class),
                mock(LocationDecisionPolicy.class), properties());

        assertThatThrownBy(() -> service.evaluate("member", "attempt-1",
                new LocationChallengeService.DecisionRequest("expired", 33.5, 126.5, 5, Instant.now())))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(error -> assertThat(((ResponseStatusException) error).getStatusCode().value()).isEqualTo(410));
    }

    @Test
    void blocksDemoLocationChallengeAndDecisionEndpointsOutsideDemoMode() {
        var challenges = mock(LocationChallengeRepository.class);
        var points = mock(VerificationPointRepository.class);
        var service = new LocationChallengeService(challenges, points, mock(LocationDecisionPolicy.class), productionProperties());

        assertThatThrownBy(() -> service.issue("member", UUID.randomUUID()))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(error -> assertThat(((ResponseStatusException) error).getStatusCode().value()).isEqualTo(403));
        assertThatThrownBy(() -> service.evaluate("member", "attempt-1",
                new LocationChallengeService.DecisionRequest("nonce", 33.5, 126.5, 5, Instant.now())))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(error -> assertThat(((ResponseStatusException) error).getStatusCode().value()).isEqualTo(403));

        verifyNoInteractions(challenges, points);
    }

    private static String sha256(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException impossible) {
            throw new AssertionError(impossible);
        }
    }

    private static OreumProperties properties() {
        return new OreumProperties(true, new OreumProperties.Location(50, 60, 120), null);
    }

    private static OreumProperties productionProperties() {
        return new OreumProperties(false, new OreumProperties.Location(50, 60, 120), null);
    }
}
