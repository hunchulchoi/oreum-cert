package link.devfor.oreumcert.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthenticationControllerIntegrationTest {
    @Autowired private MockMvc mockMvc;

    @Test
    void mockLoginUsesSessionForOnlyThatMembersProfileAndLogoutRevokesIt() throws Exception {
        var session = new MockHttpSession();
        mockMvc.perform(post("/api/v1/auth/mock/login").session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"provider\":\"DEMO\",\"providerSubject\":\"starter\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userRef").value("starter"))
                .andExpect(jsonPath("$.demo").value(true));

        mockMvc.perform(patch("/api/v1/me/profile").session(session)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"displayName\":\"오름러\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.displayName").value("오름러"));
        mockMvc.perform(get("/api/v1/me/profile").session(session))
                .andExpect(status().isOk()).andExpect(jsonPath("$.userRef").value("starter"));

        mockMvc.perform(post("/api/v1/auth/logout").session(session)).andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/me/profile").session(session)).andExpect(status().isUnauthorized());
    }

    @Test
    void withdrawalInvalidatesTheMembersSessionAndBlocksFutureProfileAccess() throws Exception {
        var session = new MockHttpSession();
        mockMvc.perform(post("/api/v1/auth/mock/login").session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"provider\":\"DEMO\",\"providerSubject\":\"withdrawal-test\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(delete("/api/v1/me").session(session)).andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/me/profile").session(session)).andExpect(status().isUnauthorized());
    }

    @Test
    void repeatedDemoProviderSubjectResolvesToOneMemberInsteadOfCreatingDuplicates() throws Exception {
        var firstSession = new MockHttpSession();
        var secondSession = new MockHttpSession();
        var request = "{\"provider\":\"DEMO\",\"providerSubject\":\"repeatable-provider-subject\"}";

        var firstLogin = mockMvc.perform(post("/api/v1/auth/mock/login").session(firstSession)
                        .contentType(MediaType.APPLICATION_JSON).content(request))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        var secondLogin = mockMvc.perform(post("/api/v1/auth/mock/login").session(secondSession)
                        .contentType(MediaType.APPLICATION_JSON).content(request))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertThat(secondLogin).isEqualTo(firstLogin);
    }

    @Test
    void rejectsUnconfiguredOAuthProviderWithoutAuthenticatingTheSession() throws Exception {
        var session = new MockHttpSession();

        mockMvc.perform(post("/api/v1/auth/mock/login").session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"provider\":\"KAKAO\",\"providerSubject\":\"unconfigured\"}"))
                .andExpect(status().isNotImplemented());
        mockMvc.perform(get("/api/v1/me/profile").session(session)).andExpect(status().isUnauthorized());
    }
}
