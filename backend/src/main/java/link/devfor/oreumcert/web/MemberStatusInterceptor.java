package link.devfor.oreumcert.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import link.devfor.oreumcert.member.MemberStatusGuard;
import org.springframework.web.servlet.HandlerInterceptor;

public class MemberStatusInterceptor implements HandlerInterceptor {
    public static final String DEMO_USER_HEADER = "X-Demo-User";
    public static final String DEMO_ROLE_HEADER = "X-Demo-Role";
    public static final String DEFAULT_USER = "starter";

    private final MemberStatusGuard guard;

    public MemberStatusInterceptor(MemberStatusGuard guard) {
        this.guard = guard;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!"POST".equalsIgnoreCase(request.getMethod())) {
            return true;
        }

        String role = request.getHeader(DEMO_ROLE_HEADER);
        if ("admin".equalsIgnoreCase(role)) {
            return true;
        }

        String userRef = request.getHeader(DEMO_USER_HEADER);
        if (userRef == null || userRef.isBlank()) {
            userRef = DEFAULT_USER;
        }

        guard.requireActive(userRef);
        return true;
    }
}
