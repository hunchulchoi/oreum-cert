package link.devfor.oreumcert.progress;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;
import org.junit.jupiter.api.Test;

class BadgeReconciliationPolicyTest {
    @Test
    void grantsAndRevokesOnlyTheDeltaSoRetriesAreIdempotent() {
        var policy = new BadgeReconciliationPolicy();

        var first = policy.reconcile(Set.of(1, 10), Set.of(1, 10, 30));
        var retry = policy.reconcile(Set.of(1, 10, 30), Set.of(1, 10, 30));
        var revoke = policy.reconcile(Set.of(1, 10, 30), Set.of(1, 10));

        assertThat(first.grant()).containsExactly(30);
        assertThat(first.revoke()).isEmpty();
        assertThat(retry.grant()).isEmpty();
        assertThat(retry.revoke()).isEmpty();
        assertThat(revoke.revoke()).containsExactly(30);
    }
}
