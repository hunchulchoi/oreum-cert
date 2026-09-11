package link.devfor.oreumcert.auth;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/public")
public class PublicIntegrationController {
    private final KakaoProperties properties;

    public PublicIntegrationController(KakaoProperties properties) {
        this.properties = properties;
    }

    @GetMapping("/integrations")
    public IntegrationResponse integrations() {
        return new IntegrationResponse(new Kakao(properties.oauthEnabled(),
                new Maps(properties.mapsEnabled(), properties.mapsEnabled() ? properties.javascriptKey() : null)));
    }

    public record IntegrationResponse(Kakao kakao) {}
    public record Kakao(boolean oauthEnabled, Maps maps) {}
    public record Maps(boolean enabled, String javascriptKey) {}
}
