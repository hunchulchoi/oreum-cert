package link.devfor.oreumcert.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import link.devfor.oreumcert.member.MemberRole;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.web.server.ResponseStatusException;

class CurrentActorResolverTest {
    @Test
    void sessionPrincipalWinsOverSpoofedDemoHeaders() {
        var request = new MockHttpServletRequest();
        var session = new MockHttpSession();
        session.setAttribute(AuthenticationService.SESSION_USER_REF, "session-member");
        session.setAttribute(AuthenticationService.SESSION_ROLE, "MEMBER");
        request.setSession(session);
        request.addHeader("X-Demo-User", "spoofed-admin");
        request.addHeader("X-Demo-Role", "admin");

        var actor = resolver(MemberRole.MEMBER).resolve(request);

        assertThat(actor).isEqualTo(new CurrentActor("session-member", MemberRole.MEMBER, false));
    }

    @Test
    void rejectsRequestsWithoutASessionEvenInDemoMode() {
        assertThatThrownBy(() -> resolver(MemberRole.MEMBER).resolve(new MockHttpServletRequest()))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("로그인이 필요");
    }

    @Test
    void resolvesRoleFromTheCurrentMemberProfileRatherThanTheSessionSnapshot() {
        var request = new MockHttpServletRequest();
        var session = new MockHttpSession();
        session.setAttribute(AuthenticationService.SESSION_USER_REF, "session-member");
        session.setAttribute(AuthenticationService.SESSION_ROLE, "ADMIN");
        request.setSession(session);

        var actor = resolver(MemberRole.MEMBER).resolve(request);

        assertThat(actor).isEqualTo(new CurrentActor("session-member", MemberRole.MEMBER, false));
    }

    @Test
    void deniesAWithdrawnMemberWhenTheirExistingSessionIsUsed() {
        var authentication = mock(AuthenticationService.class);
        when(authentication.profile("withdrawn-member")).thenThrow(AuthenticationService.unauthenticated());
        var request = new MockHttpServletRequest();
        var session = new MockHttpSession();
        session.setAttribute(AuthenticationService.SESSION_USER_REF, "withdrawn-member");
        session.setAttribute(AuthenticationService.SESSION_ROLE, "MEMBER");
        request.setSession(session);

        assertThatThrownBy(() -> new CurrentActorResolver(authentication).resolve(request))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("로그인이 필요");
    }

    private static CurrentActorResolver resolver(MemberRole role) {
        var authentication = mock(AuthenticationService.class);
        when(authentication.profile("session-member"))
                .thenReturn(new AuthenticationService.Principal("session-member", role, null, false));
        return new CurrentActorResolver(authentication);
    }
}
