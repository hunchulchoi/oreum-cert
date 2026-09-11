package link.devfor.oreumcert.auth;

import java.net.URI;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "oreum.kakao")
public record KakaoProperties(
        String restApiKey,
        String javascriptKey,
        String clientSecret,
        String redirectUri
) {
    public boolean oauthEnabled() {
        return present(restApiKey) && present(redirectUri);
    }

    public boolean mapsEnabled() {
        return present(javascriptKey);
    }

    public String resolvedRedirectUri(String publicUrl) {
        if (!present(redirectUri)) return "";
        var configured = URI.create(redirectUri.trim());
        return configured.isAbsolute() ? configured.toString() : URI.create(publicUrl).resolve(configured).toString();
    }

    private static boolean present(String value) {
        return value != null && !value.isBlank();
    }
}
