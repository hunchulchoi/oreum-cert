package link.devfor.oreumcert.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import link.devfor.oreumcert.config.OreumProperties;
import link.devfor.oreumcert.member.MemberRole;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;
import org.springframework.web.server.ResponseStatusException;

@Component
public class CurrentActorResolver implements HandlerMethodArgumentResolver {
    public static final String DEMO_USER_HEADER = "X-Demo-User";
    public static final String DEMO_ROLE_HEADER = "X-Demo-Role";
    private final OreumProperties properties;

    public CurrentActorResolver(OreumProperties properties) { this.properties = properties; }

    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        return parameter.hasParameterAnnotation(CurrentActorArgument.class)
                && parameter.getParameterType().equals(CurrentActor.class);
    }

    @Override
    public Object resolveArgument(MethodParameter parameter, ModelAndViewContainer container,
                                  NativeWebRequest webRequest, WebDataBinderFactory binderFactory) {
        return resolve(webRequest.getNativeRequest(HttpServletRequest.class));
    }

    public CurrentActor resolve(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            Object userRef = session.getAttribute(AuthenticationService.SESSION_USER_REF);
            Object role = session.getAttribute(AuthenticationService.SESSION_ROLE);
            if (userRef instanceof String member && !member.isBlank() && role instanceof String roleName) {
                try {
                    return new CurrentActor(member, MemberRole.valueOf(roleName), false);
                } catch (IllegalArgumentException ignored) { }
            }
        }
        if (!properties.demoMode()) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "로그인이 필요합니다.");
        String userRef = request.getHeader(DEMO_USER_HEADER);
        if (userRef == null || userRef.isBlank()) userRef = "starter";
        String role = request.getHeader(DEMO_ROLE_HEADER);
        return new CurrentActor(userRef, "admin".equalsIgnoreCase(role) ? MemberRole.ADMIN : MemberRole.MEMBER, true);
    }
}
