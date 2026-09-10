package link.devfor.oreumcert.verification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import link.devfor.oreumcert.location.LocationChallenge;
import link.devfor.oreumcert.location.LocationChallengeRepository;
import link.devfor.oreumcert.location.LocationDecision;
import link.devfor.oreumcert.location.LocationVerdict;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class VerificationLocationLinkPolicyTest {
    @Test
    void allowsOnlyTheRequestingUsersConsumedChallengeForThatOreum() {
        var challenges = mock(LocationChallengeRepository.class);
        var oreumId = UUID.randomUUID();
        var challenge = LocationChallenge.issue("starter", oreumId, UUID.randomUUID(), "hash", Instant.MAX);
        challenge.consume("key", new LocationDecision(LocationVerdict.REVIEW_REQUIRED, "LOW_ACCURACY", 100, 60, 0), Instant.EPOCH, 1);
        when(challenges.findById(challenge.getId())).thenReturn(Optional.of(challenge));

        assertThat(new VerificationLocationLinkPolicy(challenges).requireAttachable("starter", oreumId, challenge.getId()))
                .isEqualTo(challenge.getId());
    }

    @Test
    void refusesAnUnconsumedOrForeignChallenge() {
        var challenges = mock(LocationChallengeRepository.class);
        var challenge = LocationChallenge.issue("other", UUID.randomUUID(), UUID.randomUUID(), "hash", Instant.MAX);
        when(challenges.findById(challenge.getId())).thenReturn(Optional.of(challenge));

        assertThatThrownBy(() -> new VerificationLocationLinkPolicy(challenges)
                .requireAttachable("starter", UUID.randomUUID(), challenge.getId()))
                .isInstanceOf(ResponseStatusException.class);
    }
}
