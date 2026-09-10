package link.devfor.oreumcert.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import link.devfor.oreumcert.config.OreumProperties;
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

        var actor = resolver(true).resolve(request);

        assertThat(actor).isEqualTo(new CurrentActor("session-member", MemberRole.MEMBER, false));
    }

    @Test
    void productionModeRejectsRequestsWithoutASession() {
        assertThatThrownBy(() -> resolver(false).resolve(new MockHttpServletRequest()))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("로그인이 필요");
    }

    private static CurrentActorResolver resolver(boolean demoMode) {
        return new CurrentActorResolver(new OreumProperties(demoMode,
                new OreumProperties.Location(50, 60, 120),
                new OreumProperties.Storage("http://storage", "http://storage", "bucket", "key", "secret", "region")));
    }
}
