package link.devfor.oreumcert.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import link.devfor.oreumcert.member.MemberStatusGuard;
import link.devfor.oreumcert.auth.CurrentActorResolver;
import org.springframework.web.servlet.HandlerInterceptor;

public class MemberStatusInterceptor implements HandlerInterceptor {
    private final MemberStatusGuard guard;
    private final CurrentActorResolver actors;

    public MemberStatusInterceptor(MemberStatusGuard guard, CurrentActorResolver actors) {
        this.guard = guard;
        this.actors = actors;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!"POST".equalsIgnoreCase(request.getMethod())) {
            return true;
        }

        var actor = actors.resolve(request);
        if (actor.isAdmin()) {
            return true;
        }
        guard.requireActive(actor.userRef());
        return true;
    }
}
