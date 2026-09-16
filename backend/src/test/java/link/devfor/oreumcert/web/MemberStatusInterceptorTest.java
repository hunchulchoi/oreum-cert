package link.devfor.oreumcert.web;

import link.devfor.oreumcert.member.MemberStatusGuard;
import link.devfor.oreumcert.member.MemberSuspendedException;
import link.devfor.oreumcert.auth.CurrentActorResolver;
import link.devfor.oreumcert.auth.AuthenticationService;
import link.devfor.oreumcert.member.MemberRole;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

class MemberStatusInterceptorTest {

    @Test
    @DisplayName("ADMIN 세션 요청은 정지 여부 검사 없이 즉시 통과한다")
    void adminBypassesGuard() {
        var guard = mock(MemberStatusGuard.class);
        var interceptor = interceptor(guard);

        var request = new MockHttpServletRequest();
        request.setMethod("POST");
        session(request, "admin", MemberRole.ADMIN);
        var response = new MockHttpServletResponse();

        boolean result = interceptor.preHandle(request, response, new Object());

        assertThat(result).isTrue();
        verify(guard, never()).requireActive(org.mockito.ArgumentMatchers.anyString());
    }

    @Test
    @DisplayName("일반 회원 세션이 전달되면 guard.requireActive를 호출한다")
    void checksUserRefForMember() {
        var guard = mock(MemberStatusGuard.class);
        var interceptor = interceptor(guard);

        var request = new MockHttpServletRequest();
        request.setMethod("POST");
        session(request, "custom-user", MemberRole.MEMBER);
        var response = new MockHttpServletResponse();

        boolean result = interceptor.preHandle(request, response, new Object());

        assertThat(result).isTrue();
        verify(guard).requireActive("custom-user");
    }

    @Test
    @DisplayName("세션이 없으면 인증되지 않는다")
    void rejectsMissingSession() {
        var guard = mock(MemberStatusGuard.class);
        var interceptor = interceptor(guard);

        var request = new MockHttpServletRequest();
        request.setMethod("POST");
        var response = new MockHttpServletResponse();

        assertThatThrownBy(() -> interceptor.preHandle(request, response, new Object()))
                .isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
    }

    @Test
    @DisplayName("guard에서 MemberSuspendedException이 발생하면 인터셉터 밖으로 예외가 전파된다")
    void propagatesSuspendedException() {
        var guard = mock(MemberStatusGuard.class);
        doThrow(new MemberSuspendedException("이용이 정지된 회원입니다."))
                .when(guard).requireActive("suspended-user");

        var interceptor = interceptor(guard);

        var request = new MockHttpServletRequest();
        request.setMethod("POST");
        session(request, "suspended-user", MemberRole.MEMBER);
        var response = new MockHttpServletResponse();

        assertThatThrownBy(() -> interceptor.preHandle(request, response, new Object()))
                .isInstanceOf(MemberSuspendedException.class)
                .hasMessageContaining("이용이 정지된 회원입니다");
    }

    @Test
    @DisplayName("GET 요청은 회원 상태와 무관하게 통과한다")
    void allowsReadRequestsWithoutStatusCheck() {
        var guard = mock(MemberStatusGuard.class);
        var interceptor = interceptor(guard);

        var request = new MockHttpServletRequest("GET", "/api/v1/verifications/id/photos");

        assertThat(interceptor.preHandle(request, new MockHttpServletResponse(), new Object())).isTrue();
        verify(guard, never()).requireActive(org.mockito.ArgumentMatchers.anyString());
    }

    private static MemberStatusInterceptor interceptor(MemberStatusGuard guard) {
        var authentication = mock(link.devfor.oreumcert.auth.AuthenticationService.class);
        when(authentication.profile(anyString())).thenAnswer(invocation -> {
            var userRef = invocation.getArgument(0, String.class);
            var role = "admin".equals(userRef) ? MemberRole.ADMIN : MemberRole.MEMBER;
            return new link.devfor.oreumcert.auth.AuthenticationService.Principal(userRef, role, null, false);
        });
        return new MemberStatusInterceptor(guard, new CurrentActorResolver(authentication));
    }

    private static void session(MockHttpServletRequest request, String userRef, MemberRole role) {
        var session = new org.springframework.mock.web.MockHttpSession();
        session.setAttribute(AuthenticationService.SESSION_USER_REF, userRef);
        session.setAttribute(AuthenticationService.SESSION_ROLE, role.name());
        request.setSession(session);
    }
}
