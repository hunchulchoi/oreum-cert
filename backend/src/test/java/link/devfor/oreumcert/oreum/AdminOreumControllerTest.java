package link.devfor.oreumcert.oreum;

import java.util.List;
import java.util.UUID;
import link.devfor.oreumcert.auth.CurrentActor;
import link.devfor.oreumcert.member.MemberRole;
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

class AdminOreumControllerTest {

    @Test
    @DisplayName("관리자는 오름 목록을 조회할 수 있다")
    void listsOreumsForAdmin() {
        var service = mock(AdminOreumService.class);
        var item = new AdminOreumService.AdminOreumItem(
                UUID.randomUUID(), "darangshi", "다랑쉬오름", "구좌읍", "중급", "분화구",
                382, 1, OreumStatus.ACTIVE, 3L
        );
        var page = new PageImpl<>(List.of(item), PageRequest.of(0, 20), 1);
        when(service.list(eq(null), any())).thenReturn(page);

        var controller = new AdminOreumController(service);
        var result = controller.list(admin(), null, 0, 20);

        assertThat(result.items()).containsExactly(item);
        assertThat(result.totalItems()).isEqualTo(1);
    }

    @Test
    @DisplayName("일반 회원이 관리자 오름 목록을 조회하려고 하면 403 Forbidden 예외가 발생한다")
    void refusesListToMembers() {
        var controller = new AdminOreumController(mock(AdminOreumService.class));

        assertThatThrownBy(() -> controller.list(member(), null, 0, 20))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(e -> assertThat(((ResponseStatusException) e).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN));
    }

    @Test
    @DisplayName("관리자는 위경도 좌표가 포함된 오름 상세를 조회할 수 있다")
    void detailsOreumForAdmin() {
        var service = mock(AdminOreumService.class);
        UUID oreumId = UUID.randomUUID();
        var pointView = new AdminOreumService.AdminVerificationPointView(
                UUID.randomUUID(), "정상", 33.5234, 126.8331, 100, 1
        );
        var detail = new AdminOreumService.AdminOreumDetail(
                oreumId, "darangshi", "다랑쉬오름", "구좌읍", "중급", "분화구",
                "요약", 382, 1, true, OreumStatus.ACTIVE, 3L, pointView
        );
        when(service.detail(oreumId)).thenReturn(detail);

        var controller = new AdminOreumController(service);
        var response = controller.detail(admin(), oreumId);

        assertThat(response.id()).isEqualTo(oreumId);
        assertThat(response.verificationPoint().latitude()).isEqualTo(33.5234);
        assertThat(response.verificationPoint().longitude()).isEqualTo(126.8331);
    }

    @Test
    @DisplayName("관리자는 새 오름을 등록할 수 있다")
    void createsOreumForAdmin() {
        var service = mock(AdminOreumService.class);
        var request = new AdminOreumController.CreateRequest(
                "darangshi", "다랑쉬오름", "구좌읍", "중급", "분화구",
                "요약", 382, 1, "정상 표석", 33.52, 126.83, 100
        );
        var detail = new AdminOreumService.AdminOreumDetail(
                UUID.randomUUID(), "darangshi", "다랑쉬오름", "구좌읍", "중급", "분화구",
                "요약", 382, 1, true, OreumStatus.ACTIVE, 0L, null
        );
        when(service.create(any())).thenReturn(detail);

        var controller = new AdminOreumController(service);
        var response = controller.create(admin(), request);

        assertThat(response.slug()).isEqualTo("darangshi");
        verify(service).create(any());
    }

    @Test
    @DisplayName("관리자는 오름 상태를 변경할 수 있다")
    void changesStatusForAdmin() {
        var service = mock(AdminOreumService.class);
        UUID oreumId = UUID.randomUUID();
        var request = new AdminOreumController.StatusChangeRequest(OreumStatus.RETIRED);

        var controller = new AdminOreumController(service);
        controller.changeStatus(admin(), oreumId, request);

        verify(service).changeStatus(oreumId, OreumStatus.RETIRED);
    }

    @Test
    @DisplayName("관리자는 오름을 안전 삭제할 수 있다")
    void deletesOreumForAdmin() {
        var service = mock(AdminOreumService.class);
        UUID oreumId = UUID.randomUUID();

        var controller = new AdminOreumController(service);
        controller.delete(admin(), oreumId);

        verify(service).delete(oreumId);
    }
    private static CurrentActor admin() { return new CurrentActor("admin", MemberRole.ADMIN, false); }
    private static CurrentActor member() { return new CurrentActor("starter", MemberRole.MEMBER, false); }
}
