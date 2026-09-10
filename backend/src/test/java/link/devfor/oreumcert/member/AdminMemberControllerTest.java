package link.devfor.oreumcert.member;

import java.time.Instant;
import java.util.List;
import link.devfor.oreumcert.auth.CurrentActor;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AdminMemberControllerTest {

    @Test
    @DisplayName("관리자는 회원 목록을 조회할 수 있다")
    void listsMembersForAdmin() {
        var service = mock(AdminMemberService.class);
        var item = new AdminMemberService.AdminMemberItem(
                "starter", MemberStatus.ACTIVE, null, null, Instant.now(), Instant.now()
        );
        var page = new PageImpl<>(List.of(item), PageRequest.of(0, 20), 1);
        when(service.list(eq(null), any())).thenReturn(page);

        var controller = new AdminMemberController(service);
        var result = controller.list(admin(), null, 0, 20);

        assertThat(result.items()).containsExactly(item);
        assertThat(result.totalElements()).isEqualTo(1);
    }

    @Test
    @DisplayName("일반 회원이 관리자 회원 목록을 조회하려고 하면 403 Forbidden 예외가 발생한다")
    void refusesListToMembers() {
        var controller = new AdminMemberController(mock(AdminMemberService.class));

        assertThatThrownBy(() -> controller.list(member(), null, 0, 20))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(e -> assertThat(((ResponseStatusException) e).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN));
    }

    @Test
    @DisplayName("관리자는 회원 상태를 SUSPENDED로 변경할 수 있다")
    void updatesMemberStatusToSuspended() {
        var service = mock(AdminMemberService.class);
        var request = new AdminMemberController.StatusUpdateRequest(MemberStatus.SUSPENDED, "GPS 부정 조작 의심");
        var updatedItem = new AdminMemberService.AdminMemberItem(
                "starter", MemberStatus.SUSPENDED, "GPS 부정 조작 의심", Instant.now(), Instant.now(), Instant.now()
        );
        when(service.updateStatus(eq("starter"), eq(MemberStatus.SUSPENDED), eq("GPS 부정 조작 의심"), any()))
                .thenReturn(updatedItem);

        var controller = new AdminMemberController(service);
        var response = controller.updateStatus(admin(), "starter", request);

        assertThat(response.status()).isEqualTo(MemberStatus.SUSPENDED);
        assertThat(response.suspensionReason()).isEqualTo("GPS 부정 조작 의심");
        verify(service).updateStatus(eq("starter"), eq(MemberStatus.SUSPENDED), eq("GPS 부정 조작 의심"), any());
    }

    @Test
    @DisplayName("일반 회원이 회원 상태를 변경하려고 하면 403 Forbidden 예외가 발생한다")
    void refusesStatusUpdateToMembers() {
        var controller = new AdminMemberController(mock(AdminMemberService.class));
        var request = new AdminMemberController.StatusUpdateRequest(MemberStatus.SUSPENDED, "사유");

        assertThatThrownBy(() -> controller.updateStatus(member(), "starter", request))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(e -> assertThat(((ResponseStatusException) e).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN));
    }
    private static CurrentActor admin() { return new CurrentActor("admin", MemberRole.ADMIN, false); }
    private static CurrentActor member() { return new CurrentActor("starter", MemberRole.MEMBER, false); }
}
