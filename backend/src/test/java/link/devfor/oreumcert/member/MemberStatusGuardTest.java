package link.devfor.oreumcert.member;

import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MemberStatusGuardTest {

    @Test
    @DisplayName("활성 회원은 예외 없이 통과한다")
    void allowsActiveMember() {
        var repository = mock(MemberRepository.class);
        when(repository.findByUserRef("starter"))
                .thenReturn(Optional.of(Member.active("starter", Instant.now())));

        var guard = new MemberStatusGuard(repository);

        assertThatCode(() -> guard.requireActive("starter"))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("정지된 회원은 MemberSuspendedException 예외가 발생한다")
    void blocksSuspendedMember() {
        var repository = mock(MemberRepository.class);
        var member = Member.suspended("suspended-user", "GPS 부정 사용", Instant.now());
        when(repository.findByUserRef("suspended-user"))
                .thenReturn(Optional.of(member));

        var guard = new MemberStatusGuard(repository);

        assertThatThrownBy(() -> guard.requireActive("suspended-user"))
                .isInstanceOf(MemberSuspendedException.class)
                .hasMessageContaining("GPS 부정 사용");
    }

    @Test
    @DisplayName("등록되지 않은 데모 회원은 차단하지 않고 기본 통과한다")
    void allowsUnregisteredDemoUser() {
        var repository = mock(MemberRepository.class);
        when(repository.findByUserRef("new-demo-user")).thenReturn(Optional.empty());

        var guard = new MemberStatusGuard(repository);

        assertThatCode(() -> guard.requireActive("new-demo-user"))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("null 또는 빈 사용자 식별자는 통과한다")
    void handlesNullOrBlank() {
        var repository = mock(MemberRepository.class);
        var guard = new MemberStatusGuard(repository);

        assertThatCode(() -> guard.requireActive(null)).doesNotThrowAnyException();
        assertThatCode(() -> guard.requireActive("   ")).doesNotThrowAnyException();
    }
}
