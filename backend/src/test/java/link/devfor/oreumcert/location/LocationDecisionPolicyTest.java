package link.devfor.oreumcert.location;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class LocationDecisionPolicyTest {
    private final LocationDecisionPolicy policy = new LocationDecisionPolicy();
    private final Instant now = Instant.parse("2026-09-10T03:00:00Z");

    @Test
    void qualifiesOnlyWhenDistancePlusAccuracyIsWithinRadius() {
        var result = policy.decide(33.450000, 126.570000, 100, 50, 60,
                33.450360, 126.570000, 20, now.minusSeconds(10), now);

        assertThat(result.verdict()).isEqualTo(LocationVerdict.QUALIFIED);
        assertThat(result.reasonCode()).isEqualTo("WITHIN_POLICY");
    }

    @Test
    void uncertainBoundaryRequiresReview() {
        var result = policy.decide(33.450000, 126.570000, 100, 50, 60,
                33.450720, 126.570000, 30, now.minusSeconds(10), now);

        assertThat(result.verdict()).isEqualTo(LocationVerdict.REVIEW_REQUIRED);
        assertThat(result.reasonCode()).isEqualTo("BOUNDARY_UNCERTAIN");
    }

    @Test
    void lowAccuracyRequiresReviewBeforeDistanceCanQualify() {
        var result = policy.decide(33.450000, 126.570000, 100, 50, 60,
                33.450000, 126.570000, 51, now.minusSeconds(10), now);

        assertThat(result.verdict()).isEqualTo(LocationVerdict.REVIEW_REQUIRED);
        assertThat(result.reasonCode()).isEqualTo("LOW_ACCURACY");
    }

    @Test
    void oldMeasurementRequiresReview() {
        var result = policy.decide(33.450000, 126.570000, 100, 50, 60,
                33.450000, 126.570000, 5, now.minusSeconds(61), now);

        assertThat(result.verdict()).isEqualTo(LocationVerdict.REVIEW_REQUIRED);
        assertThat(result.reasonCode()).isEqualTo("STALE_MEASUREMENT");
    }

    @Test
    void pointBeyondRadiusIsOutOfRange() {
        var result = policy.decide(33.450000, 126.570000, 100, 50, 60,
                33.452000, 126.570000, 5, now.minusSeconds(10), now);

        assertThat(result.verdict()).isEqualTo(LocationVerdict.OUT_OF_RANGE);
        assertThat(result.reasonCode()).isEqualTo("OUT_OF_RANGE");
    }
}
