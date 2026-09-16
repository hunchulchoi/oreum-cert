package link.devfor.oreumcert.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Optional;
import link.devfor.oreumcert.member.Member;
import link.devfor.oreumcert.member.MemberRepository;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class AuthenticationServiceTest {
    @Test
    void rejectsUnconfiguredRealOAuthProvidersInsteadOfPretendingTheyWork() {
        var service = new AuthenticationService(mock(MemberRepository.class), mock(ExternalIdentityRepository.class));

        assertThatThrownBy(() -> service.mockLogin(AuthProvider.KAKAO, "provider-subject", Instant.EPOCH))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("DEMO 로그인만");
    }

    @Test
    void resolvesAnExistingProviderIdentityToItsMappedMember() {
        var members = mock(MemberRepository.class);
        var identities = mock(ExternalIdentityRepository.class);
        var member = Member.active("member-1", Instant.EPOCH);
        when(identities.findByProviderAndProviderSubject(AuthProvider.DEMO, "subject-1"))
                .thenReturn(Optional.of(ExternalIdentity.link(AuthProvider.DEMO, "subject-1", "member-1", Instant.EPOCH)));
        when(members.findByUserRef("member-1")).thenReturn(Optional.of(member));

        var principal = new AuthenticationService(members, identities).mockLogin(AuthProvider.DEMO, "subject-1", Instant.EPOCH);

        assertThat(principal.userRef()).isEqualTo("member-1");
    }

    @Test
    void keepsTheUserChosenDisplayNameWhenKakaoLoginRepeats() {
        var members = mock(MemberRepository.class);
        var identities = mock(ExternalIdentityRepository.class);
        var member = Member.active("member-1", Instant.EPOCH);
        member.updateDisplayName("내 닉네임", Instant.EPOCH);
        when(identities.findByProviderAndProviderSubject(AuthProvider.KAKAO, "subject-1"))
                .thenReturn(Optional.of(ExternalIdentity.link(AuthProvider.KAKAO, "subject-1", "member-1", Instant.EPOCH)));
        when(members.findByUserRef("member-1")).thenReturn(Optional.of(member));

        new AuthenticationService(members, identities).kakaoLogin("subject-1", "카카오닉", Instant.EPOCH.plusSeconds(1));

        assertThat(member.getDisplayName()).isEqualTo("내 닉네임");
    }

    @Test
    void truncatesKakaoDisplayNamesBeyondTheColumnLimit() {
        var members = mock(MemberRepository.class);
        when(members.save(org.mockito.ArgumentMatchers.any(Member.class))).thenAnswer(invocation -> invocation.getArgument(0));
        var service = new AuthenticationService(members, mock(ExternalIdentityRepository.class));

        var principal = service.kakaoLogin("subject-long", "가".repeat(150), Instant.EPOCH);

        assertThat(principal.displayName().length()).isLessThanOrEqualTo(100);
    }

    @Test
    void trimsDisplayNameUpdatesAndRejectsWhitespaceOnlyNames() {
        var members = mock(MemberRepository.class);
        var member = Member.active("member-1", Instant.EPOCH);
        when(members.findByUserRef("member-1")).thenReturn(Optional.of(member));
        var service = new AuthenticationService(members, mock(ExternalIdentityRepository.class));

        service.updateProfile("member-1", "  오름러  ", Instant.EPOCH.plusSeconds(1));

        assertThat(member.getDisplayName()).isEqualTo("오름러");
        assertThatThrownBy(() -> service.updateProfile("member-1", "   ", Instant.EPOCH))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void withdrawsMemberSoTheSameSessionCanNoLongerReadTheirProfile() {
        var members = mock(MemberRepository.class);
        var member = Member.active("member-1", Instant.EPOCH);
        when(members.findByUserRef("member-1")).thenReturn(Optional.of(member));
        var service = new AuthenticationService(members, mock(ExternalIdentityRepository.class));

        service.withdraw("member-1", Instant.EPOCH.plusSeconds(1));

        assertThat(member.isWithdrawn()).isTrue();
        assertThatThrownBy(() -> service.profile("member-1"))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("로그인이 필요");
    }
}
