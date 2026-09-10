package link.devfor.oreumcert.oreum;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import link.devfor.oreumcert.location.LocationChallengeRepository;
import link.devfor.oreumcert.verification.VerificationRecordRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminOreumServiceTest {

    @Mock
    private OreumRepository oreums;
    @Mock
    private VerificationPointRepository verificationPoints;
    @Mock
    private VerificationRecordRepository verifications;
    @Mock
    private LocationChallengeRepository locationChallenges;

    private AdminOreumService service;

    @BeforeEach
    void setUp() {
        service = new AdminOreumService(
                oreums,
                verificationPoints,
                verifications,
                locationChallenges,
                new OreumDeletionPolicy()
        );
    }

    @Test
    @DisplayName("신규 오름 생성 시 오름과 인증지점(policy_version=1)이 함께 저장된다")
    void createsOreumWithVerificationPoint() {
        var cmd = new AdminOreumService.CreateOreumCommand(
                "darangshi", "다랑쉬오름", "구좌읍", "중급", "분화구",
                "오름의 여왕", 382, 1, "정상 표석 앞", 33.5234, 126.8331, 100
        );

        when(oreums.save(any(Oreum.class))).thenAnswer(inv -> inv.getArgument(0));
        when(verificationPoints.save(any(VerificationPoint.class))).thenAnswer(inv -> inv.getArgument(0));

        var detail = service.create(cmd);

        assertThat(detail.name()).isEqualTo("다랑쉬오름");
        assertThat(detail.slug()).isEqualTo("darangshi");
        assertThat(detail.status()).isEqualTo(OreumStatus.ACTIVE);
        assertThat(detail.verificationPoint().policyVersion()).isEqualTo(1);
        assertThat(detail.verificationPoint().latitude()).isEqualTo(33.5234);
        assertThat(detail.verificationPoint().longitude()).isEqualTo(126.8331);
        assertThat(detail.verificationPoint().radiusMeters()).isEqualTo(100);

        verify(oreums).save(any(Oreum.class));
        verify(verificationPoints, org.mockito.Mockito.times(1)).save(any(VerificationPoint.class));
    }

    @Test
    @DisplayName("인증지점 변경 시 기존 지점은 비활성화되고 policy_version이 1 증가한 새 지점이 생성된다")
    void updatesVerificationPointWithIncrementedPolicyVersion() {
        UUID oreumId = UUID.randomUUID();
        Oreum oreum = Oreum.create(oreumId, "darangshi", "다랑쉬오름", "구좌읍", "중급", "분화구", "요약", 382, 1, true);
        VerificationPoint oldPoint = VerificationPoint.create(UUID.randomUUID(), oreum, "옛 정상", 33.5, 126.8, 100, 1);

        when(oreums.findById(oreumId)).thenReturn(Optional.of(oreum));
        when(verificationPoints.findByOreumIdAndActiveTrue(oreumId)).thenReturn(Optional.of(oldPoint));
        when(verificationPoints.save(any(VerificationPoint.class))).thenAnswer(inv -> inv.getArgument(0));

        var cmd = new AdminOreumService.UpdateVerificationPointCommand("새 정상 데크", 33.501, 126.801, 120);
        var updatedPoint = service.updateVerificationPoint(oreumId, cmd);

        assertThat(oldPoint.isActive()).isFalse();
        assertThat(updatedPoint.label()).isEqualTo("새 정상 데크");
        assertThat(updatedPoint.policyVersion()).isEqualTo(2);
        assertThat(updatedPoint.radiusMeters()).isEqualTo(120);
        assertThat(updatedPoint.latitude()).isEqualTo(33.501);

        verify(verificationPoints).save(oldPoint);
        verify(verificationPoints, org.mockito.Mockito.times(2)).save(any(VerificationPoint.class));
    }

    @Test
    @DisplayName("오름 상태를 RETIRED나 HIDDEN으로 변경할 수 있다")
    void changesOreumStatus() {
        UUID oreumId = UUID.randomUUID();
        Oreum oreum = Oreum.create(oreumId, "darangshi", "다랑쉬오름", "구좌읍", "중급", "분화구", "요약", 382, 1, true);

        when(oreums.findById(oreumId)).thenReturn(Optional.of(oreum));
        when(oreums.save(any(Oreum.class))).thenAnswer(inv -> inv.getArgument(0));

        service.changeStatus(oreumId, OreumStatus.RETIRED);

        assertThat(oreum.getStatus()).isEqualTo(OreumStatus.RETIRED);
        verify(oreums).save(oreum);
    }

    @Test
    @DisplayName("사용자 검증 기록이 존재하는 오름은 삭제 시 409 Conflict 예외가 발생한다")
    void preventsDeletionWhenVerificationsExist() {
        UUID oreumId = UUID.randomUUID();
        when(verifications.countByOreumId(oreumId)).thenReturn(2L);
        when(locationChallenges.countByOreumId(oreumId)).thenReturn(0L);

        assertThatThrownBy(() -> service.delete(oreumId))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("검증 기록이 존재하여 삭제할 수 없습니다");

        verify(oreums, never()).delete(any(Oreum.class));
    }

    @Test
    @DisplayName("사용자 검증 및 챌린지 기록이 없는 오름은 안전하게 삭제된다")
    void deletesOreumWhenNoHistory() {
        UUID oreumId = UUID.randomUUID();
        Oreum oreum = Oreum.create(oreumId, "test", "테스트오름", "구좌읍", "쉬움", "숲길", "요약", 100, 99, true);
        VerificationPoint point = VerificationPoint.create(UUID.randomUUID(), oreum, "정상", 33.5, 126.8, 100, 1);

        when(verifications.countByOreumId(oreumId)).thenReturn(0L);
        when(locationChallenges.countByOreumId(oreumId)).thenReturn(0L);
        when(oreums.findById(oreumId)).thenReturn(Optional.of(oreum));
        when(verificationPoints.findByOreumId(oreumId)).thenReturn(List.of(point));

        service.delete(oreumId);

        verify(verificationPoints).deleteAll(List.of(point));
        verify(oreums).delete(oreum);
    }
}
