package link.devfor.oreumcert.verification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class VerificationStateMachineTest {
    private final VerificationStateMachine states = new VerificationStateMachine();

    @Test
    void advancesThroughAutomaticHandlingToManualReview() {
        assertThat(states.transition(VerificationStatus.UPLOADED, VerificationStatus.PROCESSING, null))
                .isEqualTo(VerificationStatus.PROCESSING);
        assertThat(states.transition(VerificationStatus.PROCESSING, VerificationStatus.REVIEW_PENDING, null))
                .isEqualTo(VerificationStatus.REVIEW_PENDING);
    }

    @Test
    void requiresAReasonForAdministratorDecisionAndRereview() {
        assertThatThrownBy(() -> states.transition(VerificationStatus.REVIEW_PENDING, VerificationStatus.APPROVED, " "))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(states.transition(VerificationStatus.REJECTED, VerificationStatus.REVIEW_PENDING, "재심사 요청"))
                .isEqualTo(VerificationStatus.REVIEW_PENDING);
    }

    @Test
    void refusesToBypassReviewWithAutomaticApproval() {
        assertThatThrownBy(() -> states.transition(VerificationStatus.PROCESSING, VerificationStatus.APPROVED, "승인"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
