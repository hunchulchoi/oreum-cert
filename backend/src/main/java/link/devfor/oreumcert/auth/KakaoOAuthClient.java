package link.devfor.oreumcert.auth;

public interface KakaoOAuthClient {
    Profile exchange(String authorizationCode);

    record Profile(String subject, String displayName) {}
}
