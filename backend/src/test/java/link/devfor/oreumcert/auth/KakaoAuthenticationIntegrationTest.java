package link.devfor.oreumcert.auth;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;

@SpringBootTest(properties = {
        "oreum.public-url=https://oreum.devfor.link",
        "oreum.kakao.rest-api-key=test-rest-key",
        "oreum.kakao.javascript-key=test-js-key",
        "oreum.kakao.client-secret=test-client-secret",
        "oreum.kakao.redirect-uri=/api/v1/auth/kakao/callback"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(KakaoAuthenticationIntegrationTest.KakaoClientConfiguration.class)
class KakaoAuthenticationIntegrationTest {
    @Autowired private MockMvc mockMvc;

    @Test
    void publishesOnlyTheBrowserSafeMapsConfiguration() throws Exception {
        mockMvc.perform(get("/api/v1/public/integrations"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.kakao.oauthEnabled").value(true))
                .andExpect(jsonPath("$.kakao.maps.enabled").value(true))
                .andExpect(jsonPath("$.kakao.maps.javascriptKey").value("test-js-key"))
                .andExpect(jsonPath("$.kakao.clientSecret").doesNotExist())
                .andExpect(jsonPath("$.kakao.restApiKey").doesNotExist());
    }

    @Test
    void completesKakaoCallbackOnlyForTheStateIssuedToTheSameSession() throws Exception {
        var session = new MockHttpSession();
        mockMvc.perform(get("/api/v1/auth/kakao").session(session))
                .andExpect(status().is3xxRedirection());

        var state = (String) session.getAttribute(KakaoAuthenticationController.OAUTH_STATE_SESSION_KEY);
        mockMvc.perform(get("/api/v1/auth/kakao/callback")
                        .param("code", "verified-code").param("state", state).session(session))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/?login=kakao"));

        mockMvc.perform(get("/api/v1/me/profile").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userRef").value("kakao-123456"))
                .andExpect(jsonPath("$.displayName").value("카카오 오름러"));
    }

    @Test
    void rejectsACallbackWhoseStateWasNotIssuedToTheSession() throws Exception {
        mockMvc.perform(get("/api/v1/auth/kakao/callback")
                        .param("code", "verified-code").param("state", "forged"))
                .andExpect(status().isBadRequest());
    }

    @TestConfiguration
    static class KakaoClientConfiguration {
        @Bean
        @Primary
        KakaoOAuthClient kakaoOAuthClient() {
            return authorizationCode -> new KakaoOAuthClient.Profile("123456", "카카오 오름러");
        }
    }
}
