package link.devfor.oreumcert.verification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class VerificationControllerTest {
    @Test
    void letsAdminAdvanceVerificationAndReturnsNewState() {
        var workflow = mock(VerificationWorkflowService.class);
        var record = VerificationRecord.create("starter", UUID.randomUUID(), Instant.EPOCH);
        record.transitionTo(VerificationStatus.PROCESSING, null, Instant.EPOCH);
        record.transitionTo(VerificationStatus.REVIEW_PENDING, null, Instant.EPOCH);
        record.transitionTo(VerificationStatus.APPROVED, "검토 완료", Instant.EPOCH);
        when(workflow.transition(any(), any(), any(), any(), any())).thenReturn(record);
        var controller = new VerificationController(workflow);

        assertThat(controller.transition("admin", "admin", UUID.randomUUID(),
                new VerificationController.TransitionRequest(VerificationStatus.APPROVED, "검토 완료")).status())
                .isEqualTo(VerificationStatus.APPROVED);
    }

    @Test
    void refusesNonAdminStatusChange() {
        var controller = new VerificationController(mock(VerificationWorkflowService.class));
        assertThatThrownBy(() -> controller.transition("starter", "member", UUID.randomUUID(),
                new VerificationController.TransitionRequest(VerificationStatus.APPROVED, "검토 완료")))
                .isInstanceOf(ResponseStatusException.class);
    }
}
