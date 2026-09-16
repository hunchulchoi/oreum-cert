package link.devfor.oreumcert.web;

import link.devfor.oreumcert.member.MemberStatusGuard;
import link.devfor.oreumcert.auth.CurrentActorResolver;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import java.util.List;

@Configuration
public class MemberWebMvcConfiguration implements WebMvcConfigurer {
    private final MemberStatusGuard guard;
    private final CurrentActorResolver actors;

    public MemberWebMvcConfiguration(MemberStatusGuard guard, CurrentActorResolver actors) {
        this.guard = guard;
        this.actors = actors;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new MemberStatusInterceptor(guard, actors))
                .addPathPatterns(
                        "/api/v1/oreums/*/verifications",
                        "/api/v1/verifications/*/photos",
                        "/api/v1/me/avatar"
                )
                .excludePathPatterns(
                        "/api/v1/admin/**"
                );
    }

    @Override
    public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
        resolvers.add(actors);
    }
}
