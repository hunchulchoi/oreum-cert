package link.devfor.oreumcert.progress;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class BadgePolicyTest {
    @Test
    void derivesAllEligibleBadgesFromDistinctApprovedOreumCount() {
        assertThat(new BadgePolicy().earnedFor(30)).containsExactly(1, 10, 30);
        assertThat(new BadgePolicy().earnedFor(29)).containsExactly(1, 10);
    }
}
