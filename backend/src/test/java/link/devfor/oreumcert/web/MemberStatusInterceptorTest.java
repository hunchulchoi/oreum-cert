package link.devfor.oreumcert.web;

import link.devfor.oreumcert.member.MemberStatusGuard;
import link.devfor.oreumcert.member.MemberSuspendedException;
import link.devfor.oreumcert.auth.CurrentActorResolver;
import link.devfor.oreumcert.config.OreumProperties;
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

class MemberStatusInterceptorTest {

    @Test
    @DisplayName("X-Demo-Role이 admin인 요청은 정지 여부 검사 없이 즉시 통과한다")
    void adminBypassesGuard() {
        var guard = mock(MemberStatusGuard.class);
        var interceptor = interceptor(guard);

        var request = new MockHttpServletRequest();
        request.setMethod("POST");
        request.addHeader("X-Demo-Role", "admin");
        request.addHeader("X-Demo-User", "suspended-user");
        var response = new MockHttpServletResponse();

        boolean result = interceptor.preHandle(request, response, new Object());

        assertThat(result).isTrue();
        verify(guard, never()).requireActive(org.mockito.ArgumentMatchers.anyString());
    }

    @Test
    @DisplayName("일반 회원의 X-Demo-User가 전달되면 guard.requireActive를 호출한다")
    void checksUserRefForMember() {
        var guard = mock(MemberStatusGuard.class);
        var interceptor = interceptor(guard);

        var request = new MockHttpServletRequest();
        request.setMethod("POST");
        request.addHeader("X-Demo-Role", "member");
        request.addHeader("X-Demo-User", "custom-user");
        var response = new MockHttpServletResponse();

        boolean result = interceptor.preHandle(request, response, new Object());

        assertThat(result).isTrue();
        verify(guard).requireActive("custom-user");
    }

    @Test
    @DisplayName("X-Demo-User 헤더가 누락되면 기본값 starter로 검사한다")
    void defaultsToStarterWhenHeaderMissing() {
        var guard = mock(MemberStatusGuard.class);
        var interceptor = interceptor(guard);

        var request = new MockHttpServletRequest();
        request.setMethod("POST");
        var response = new MockHttpServletResponse();

        boolean result = interceptor.preHandle(request, response, new Object());

        assertThat(result).isTrue();
        verify(guard).requireActive("starter");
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
        request.addHeader("X-Demo-User", "suspended-user");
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
        var properties = new OreumProperties(true, new OreumProperties.Location(50, 60, 120),
                new OreumProperties.Storage("http://storage", "http://storage", "bucket", "key", "secret", "region"));
        return new MemberStatusInterceptor(guard, new CurrentActorResolver(properties));
    }
}
