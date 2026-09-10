package link.devfor.oreumcert.verification;

import java.time.Instant;
import java.util.UUID;
import link.devfor.oreumcert.auth.CurrentActor;
import link.devfor.oreumcert.member.MemberRole;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AdminVerificationDecisionControllerTest {

    @Test
    @DisplayName("관리자는 검토 대기 인증을 승인하고 판정자와 사유를 감사 흐름에 전달한다")
    void approvesAsAdmin() {
        var workflow = mock(VerificationWorkflowService.class);
        var record = VerificationRecord.create("starter", UUID.randomUUID(), Instant.EPOCH);
        var verificationId = record.getId();
        record.transitionTo(VerificationStatus.PROCESSING, null, Instant.EPOCH);
        record.transitionTo(VerificationStatus.REVIEW_PENDING, null, Instant.EPOCH);
        record.transitionTo(VerificationStatus.APPROVED, "현장 사진과 GPS 판정 일치", Instant.EPOCH);
        when(workflow.transition(eq(verificationId), eq(VerificationStatus.APPROVED), eq("reviewer-1"),
                eq("현장 사진과 GPS 판정 일치"), any())).thenReturn(record);

        var controller = new AdminVerificationDecisionController(workflow);
        var result = controller.decide(admin("reviewer-1"), verificationId,
                new AdminVerificationDecisionController.DecisionRequest(
                        VerificationStatus.APPROVED, "현장 사진과 GPS 판정 일치"));

        assertThat(result.status()).isEqualTo(VerificationStatus.APPROVED);
        verify(workflow).transition(eq(verificationId), eq(VerificationStatus.APPROVED), eq("reviewer-1"),
                eq("현장 사진과 GPS 판정 일치"), any());
    }

    @Test
    @DisplayName("일반 회원은 관리자 판정을 실행할 수 없다")
    void deniesMembers() {
        var controller = new AdminVerificationDecisionController(mock(VerificationWorkflowService.class));

        assertThatThrownBy(() -> controller.decide(member(), UUID.randomUUID(),
                new AdminVerificationDecisionController.DecisionRequest(VerificationStatus.REJECTED, "사진이 기준을 충족하지 않습니다.")))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(exception -> assertThat(((ResponseStatusException) exception).getStatusCode())
                        .isEqualTo(HttpStatus.FORBIDDEN));
    }

    @Test
    @DisplayName("관리자 판정은 승인·반려·재심사 요청 상태로만 제한한다")
    void rejectsNonReviewDecisionStatuses() {
        var controller = new AdminVerificationDecisionController(mock(VerificationWorkflowService.class));

        assertThatThrownBy(() -> controller.decide(admin("reviewer-1"), UUID.randomUUID(),
                new AdminVerificationDecisionController.DecisionRequest(VerificationStatus.PROCESSING, "처리 중")))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(exception -> assertThat(((ResponseStatusException) exception).getStatusCode())
                        .isEqualTo(HttpStatus.BAD_REQUEST));
    }
    private static CurrentActor admin(String userRef) { return new CurrentActor(userRef, MemberRole.ADMIN, false); }
    private static CurrentActor member() { return new CurrentActor("starter", MemberRole.MEMBER, false); }
}
