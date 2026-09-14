package link.devfor.oreumcert.auth;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.UriComponentsBuilder;

@RestController
@RequestMapping("/api/v1/auth/kakao")
public class KakaoAuthenticationController {
    public static final String OAUTH_STATE_SESSION_KEY = "oreum.auth.kakao-state";
    private static final SecureRandom RANDOM = new SecureRandom();
    private final KakaoProperties properties;
    private final KakaoOAuthClient client;
    private final AuthenticationService authentication;
    private final String publicUrl;

    public KakaoAuthenticationController(KakaoProperties properties, KakaoOAuthClient client,
                                         AuthenticationService authentication,
                                         @Value("${oreum.public-url:https://oreum.devfor.link}") String publicUrl) {
        this.properties = properties;
        this.client = client;
        this.authentication = authentication;
        this.publicUrl = publicUrl;
    }

    @GetMapping
    public void authorize(HttpSession session, HttpServletResponse response) throws IOException {
        requireEnabled();
        var state = new byte[32];
        RANDOM.nextBytes(state);
        var encodedState = Base64.getUrlEncoder().withoutPadding().encodeToString(state);
        session.setAttribute(OAUTH_STATE_SESSION_KEY, encodedState);
        var location = UriComponentsBuilder.fromUriString("https://kauth.kakao.com/oauth/authorize")
                .queryParam("response_type", "code")
                .queryParam("client_id", properties.restApiKey())
                .queryParam("redirect_uri", properties.resolvedRedirectUri(publicUrl))
                .queryParam("state", encodedState)
                .build(true).toUriString();
        response.sendRedirect(location);
    }

    @GetMapping("/callback")
    public void callback(@RequestParam(required = false) String code, @RequestParam(required = false) String state,
                         @RequestParam(required = false) String error, HttpSession session,
                         HttpServletRequest request, HttpServletResponse response) throws IOException {
        requireEnabled();
        var expected = session.getAttribute(OAUTH_STATE_SESSION_KEY);
        session.removeAttribute(OAUTH_STATE_SESSION_KEY);
        var validState = expected instanceof String expectedState && state != null
                && MessageDigest.isEqual(expectedState.getBytes(StandardCharsets.UTF_8), state.getBytes(StandardCharsets.UTF_8));
        if (error != null) {
            response.sendRedirect(validState && "access_denied".equals(error) ? "/?login=cancelled" : "/?login=failed");
            return;
        }
        if (!validState || code == null) {
            response.sendRedirect("/?login=failed");
            return;
        }
        try {
            var profile = client.exchange(code);
            var principal = authentication.kakaoLogin(profile.subject(), profile.displayName(), java.time.Instant.now());
            request.changeSessionId();
            session.setAttribute(AuthenticationService.SESSION_USER_REF, principal.userRef());
            session.setAttribute(AuthenticationService.SESSION_ROLE, principal.role().name());
            response.sendRedirect("/?login=kakao");
        } catch (ResponseStatusException exception) {
            response.sendRedirect("/?login=failed");
        }
    }

    private void requireEnabled() {
        if (!properties.oauthEnabled()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "카카오 로그인이 아직 설정되지 않았습니다.");
        }
    }
}
