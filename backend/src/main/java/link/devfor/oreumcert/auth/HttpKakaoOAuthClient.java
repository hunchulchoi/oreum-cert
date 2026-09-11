package link.devfor.oreumcert.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
class HttpKakaoOAuthClient implements KakaoOAuthClient {
    private static final URI TOKEN_URI = URI.create("https://kauth.kakao.com/oauth/token");
    private static final URI PROFILE_URI = URI.create("https://kapi.kakao.com/v2/user/me");
    private final HttpClient client = HttpClient.newHttpClient();
    private final ObjectMapper objectMapper;
    private final KakaoProperties properties;
    private final String publicUrl;

    HttpKakaoOAuthClient(ObjectMapper objectMapper, KakaoProperties properties,
                         @Value("${oreum.public-url:https://oreum.devfor.link}") String publicUrl) {
        this.objectMapper = objectMapper;
        this.properties = properties;
        this.publicUrl = publicUrl;
    }

    @Override
    public Profile exchange(String authorizationCode) {
        var token = token(authorizationCode);
        var profile = request(HttpRequest.newBuilder(PROFILE_URI)
                .header("Authorization", "Bearer " + token)
                .GET().build());
        var subject = requiredText(profile, "id");
        var displayName = firstText(profile, "properties", "nickname");
        if (displayName == null) displayName = firstText(profile, "kakao_account", "profile", "nickname");
        return new Profile(subject, displayName);
    }

    private String token(String authorizationCode) {
        var form = new LinkedHashMap<String, String>();
        form.put("grant_type", "authorization_code");
        form.put("client_id", properties.restApiKey());
        form.put("redirect_uri", properties.resolvedRedirectUri(publicUrl));
        form.put("code", authorizationCode);
        if (properties.clientSecret() != null && !properties.clientSecret().isBlank()) {
            form.put("client_secret", properties.clientSecret());
        }
        var response = request(HttpRequest.newBuilder(TOKEN_URI)
                .header("Content-Type", "application/x-www-form-urlencoded;charset=utf-8")
                .POST(HttpRequest.BodyPublishers.ofString(form(form))).build());
        return requiredText(response, "access_token");
    }

    private JsonNode request(HttpRequest request) {
        try {
            var response = client.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "카카오 로그인 서버와 통신하지 못했습니다.");
            }
            return objectMapper.readTree(response.body());
        } catch (IOException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "카카오 로그인 서버와 통신하지 못했습니다.", exception);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "카카오 로그인 요청이 중단되었습니다.", exception);
        }
    }

    private static String form(Map<String, String> fields) {
        return fields.entrySet().stream().map(entry -> URLEncoder.encode(entry.getKey(), StandardCharsets.UTF_8)
                + "=" + URLEncoder.encode(entry.getValue(), StandardCharsets.UTF_8)).collect(java.util.stream.Collectors.joining("&"));
    }

    private static String requiredText(JsonNode node, String field) {
        var value = node.path(field).asText();
        if (value == null || value.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "카카오 로그인 응답이 올바르지 않습니다.");
        }
        return value;
    }

    private static String firstText(JsonNode node, String... fields) {
        for (var field : fields) node = node.path(field);
        var value = node.asText();
        return value == null || value.isBlank() ? null : value;
    }
}
