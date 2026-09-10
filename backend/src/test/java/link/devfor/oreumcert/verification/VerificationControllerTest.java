package link.devfor.oreumcert.verification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;

import java.time.Instant;
import java.util.UUID;
import link.devfor.oreumcert.progress.ProgressService;
import link.devfor.oreumcert.auth.CurrentActor;
import link.devfor.oreumcert.member.MemberRole;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class VerificationControllerTest {
    @Test
    void returnsOnlyCurrentUsersVerificationSummaries() {
        var query = mock(VerificationRecordQueryService.class);
        when(query.mine("starter")).thenReturn(java.util.List.of());
        var controller = new VerificationController(mock(VerificationCreationService.class), mock(VerificationWorkflowService.class), query, mock(ProgressService.class));

        assertThat(controller.mine(member())).isEmpty();
        verify(query).mine("starter");
    }

    @Test
    void returnsTheSharedProgressSnapshotForCurrentUser() {
        var progress = mock(ProgressService.class);
        var snapshot = new ProgressService.Snapshot(2, 100, java.util.List.of(1));
        when(progress.snapshot("starter")).thenReturn(snapshot);
        var controller = new VerificationController(mock(VerificationCreationService.class), mock(VerificationWorkflowService.class),
                mock(VerificationRecordQueryService.class), progress);

        assertThat(controller.progress(member())).isEqualTo(snapshot);
    }

    @Test
    void createsUploadedVerificationForCurrentUser() {
        var creation = mock(VerificationCreationService.class);
        var workflow = mock(VerificationWorkflowService.class);
        var record = VerificationRecord.create("starter", UUID.randomUUID(), Instant.EPOCH);
        when(creation.create(any(), any(), any(), any())).thenReturn(record);
        var controller = new VerificationController(creation, workflow, mock(VerificationRecordQueryService.class), mock(ProgressService.class));

        assertThat(controller.create(member(), record.getId(), null).status()).isEqualTo(VerificationStatus.UPLOADED);
        verify(creation).create(org.mockito.ArgumentMatchers.eq("starter"), org.mockito.ArgumentMatchers.eq(record.getId()),
                org.mockito.ArgumentMatchers.isNull(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void letsAdminAdvanceVerificationAndReturnsNewState() {
        var workflow = mock(VerificationWorkflowService.class);
        var record = VerificationRecord.create("starter", UUID.randomUUID(), Instant.EPOCH);
        record.transitionTo(VerificationStatus.PROCESSING, null, Instant.EPOCH);
        record.transitionTo(VerificationStatus.REVIEW_PENDING, null, Instant.EPOCH);
        record.transitionTo(VerificationStatus.APPROVED, "검토 완료", Instant.EPOCH);
        when(workflow.transition(any(), any(), any(), any(), any())).thenReturn(record);
        var controller = new VerificationController(mock(VerificationCreationService.class), workflow, mock(VerificationRecordQueryService.class), mock(ProgressService.class));

        assertThat(controller.transition(admin(), UUID.randomUUID(),
                new VerificationController.TransitionRequest(VerificationStatus.APPROVED, "검토 완료")).status())
                .isEqualTo(VerificationStatus.APPROVED);
    }

    @Test
    void refusesNonAdminStatusChange() {
        var controller = new VerificationController(mock(VerificationCreationService.class), mock(VerificationWorkflowService.class), mock(VerificationRecordQueryService.class), mock(ProgressService.class));
        assertThatThrownBy(() -> controller.transition(member(), UUID.randomUUID(),
                new VerificationController.TransitionRequest(VerificationStatus.APPROVED, "검토 완료")))
                .isInstanceOf(ResponseStatusException.class);
    }
    private static CurrentActor member() { return new CurrentActor("starter", MemberRole.MEMBER, false); }
    private static CurrentActor admin() { return new CurrentActor("admin", MemberRole.ADMIN, false); }
}
