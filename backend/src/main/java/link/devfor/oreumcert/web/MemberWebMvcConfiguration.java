package link.devfor.oreumcert.web;

import link.devfor.oreumcert.member.MemberStatusGuard;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class MemberWebMvcConfiguration implements WebMvcConfigurer {
    private final MemberStatusGuard guard;

    public MemberWebMvcConfiguration(MemberStatusGuard guard) {
        this.guard = guard;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new MemberStatusInterceptor(guard))
                .addPathPatterns(
                        "/api/v1/oreums/*/verifications",
                        "/api/v1/verifications/*/photos"
                )
                .excludePathPatterns(
                        "/api/v1/admin/**"
                );
    }
}
