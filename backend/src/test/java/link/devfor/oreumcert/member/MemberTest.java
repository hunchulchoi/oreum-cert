package link.devfor.oreumcert.member;

import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class MemberTest {

    @Test
    @DisplayName("회원 생성 시 기본 상태는 ACTIVE 이다")
    void defaultsToActive() {
        var now = Instant.parse("2026-09-10T10:00:00Z");
        var member = Member.active("starter", now);

        assertThat(member.getUserRef()).isEqualTo("starter");
        assertThat(member.getStatus()).isEqualTo(MemberStatus.ACTIVE);
        assertThat(member.isSuspended()).isFalse();
        assertThat(member.getSuspensionReason()).isNull();
        assertThat(member.getSuspendedAt()).isNull();
        assertThat(member.getCreatedAt()).isEqualTo(now);
    }

    @Test
    @DisplayName("회원 정지 시 상태가 SUSPENDED로 변경되고 정지 사유와 시각이 기록된다")
    void suspendsMember() {
        var createTime = Instant.parse("2026-09-10T10:00:00Z");
        var suspendTime = Instant.parse("2026-09-10T12:00:00Z");
        var member = Member.active("hiker-1", createTime);

        member.suspend("부정 위치 제출 의심", suspendTime);

        assertThat(member.getStatus()).isEqualTo(MemberStatus.SUSPENDED);
        assertThat(member.isSuspended()).isTrue();
        assertThat(member.getSuspensionReason()).isEqualTo("부정 위치 제출 의심");
        assertThat(member.getSuspendedAt()).isEqualTo(suspendTime);
        assertThat(member.getUpdatedAt()).isEqualTo(suspendTime);
    }

    @Test
    @DisplayName("프로필 사진을 등록하면 저장소 키와 형식이 기록되고 삭제하면 초기화된다")
    void updatesAndClearsAvatar() {
        var member = Member.active("starter", Instant.parse("2026-09-10T10:00:00Z"));

        member.updateAvatar("private/avatars/starter/a.png", "image/png", Instant.parse("2026-09-10T11:00:00Z"));

        assertThat(member.getAvatarObjectKey()).isEqualTo("private/avatars/starter/a.png");
        assertThat(member.getAvatarContentType()).isEqualTo("image/png");
        assertThat(member.hasAvatar()).isTrue();
        assertThat(member.getUpdatedAt()).isEqualTo(Instant.parse("2026-09-10T11:00:00Z"));

        member.clearAvatar(Instant.parse("2026-09-10T12:00:00Z"));

        assertThat(member.getAvatarObjectKey()).isNull();
        assertThat(member.getAvatarContentType()).isNull();
        assertThat(member.hasAvatar()).isFalse();
    }

    @Test
    @DisplayName("정지 해제 시 상태가 ACTIVE로 변경되고 정지 사유와 시각이 초기화된다")
    void activatesSuspendedMember() {
        var createTime = Instant.parse("2026-09-10T10:00:00Z");
        var suspendTime = Instant.parse("2026-09-10T12:00:00Z");
        var activateTime = Instant.parse("2026-09-10T14:00:00Z");
        var member = Member.suspended("hiker-1", "부정 위치 제출 의심", createTime);

        member.activate(activateTime);

        assertThat(member.getStatus()).isEqualTo(MemberStatus.ACTIVE);
        assertThat(member.isSuspended()).isFalse();
        assertThat(member.getSuspensionReason()).isNull();
        assertThat(member.getSuspendedAt()).isNull();
        assertThat(member.getUpdatedAt()).isEqualTo(activateTime);
    }
}
