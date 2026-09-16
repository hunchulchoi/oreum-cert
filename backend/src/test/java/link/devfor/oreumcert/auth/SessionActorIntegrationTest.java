package link.devfor.oreumcert.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.UUID;
import link.devfor.oreumcert.location.LocationChallengeRepository;
import link.devfor.oreumcert.member.Member;
import link.devfor.oreumcert.member.MemberRepository;
import link.devfor.oreumcert.oreum.Oreum;
import link.devfor.oreumcert.oreum.OreumRepository;
import link.devfor.oreumcert.oreum.OreumStatus;
import link.devfor.oreumcert.oreum.VerificationPoint;
import link.devfor.oreumcert.oreum.VerificationPointRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SessionActorIntegrationTest {
    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private MemberRepository members;
    @Autowired private OreumRepository oreums;
    @Autowired private VerificationPointRepository points;
    @Autowired private LocationChallengeRepository challenges;
    private UUID oreumId;

    @BeforeEach
    void setUp() {
        members.findByUserRef("session-member").ifPresent(existing -> {
            members.delete(existing);
            members.flush();
        });
        members.save(Member.active("session-member", Instant.now()));
        var oreum = oreums.save(new Oreum(UUID.randomUUID(), "session-actor-test", "세션 오름", "제주", "초급", "테스트",
                "요약", 10, null, true, OreumStatus.ACTIVE));
        oreumId = oreum.getId();
        points.save(VerificationPoint.create(UUID.randomUUID(), oreum, "인증 지점", 33.5, 126.5, 100, 1));
    }

    @Test
    void sessionMemberWinsOverSpoofedDemoHeaderForLocationChallengeOwnership() throws Exception {
        var session = new MockHttpSession();
        session.setAttribute(AuthenticationService.SESSION_USER_REF, "session-member");
        session.setAttribute(AuthenticationService.SESSION_ROLE, "MEMBER");

        var response = mockMvc.perform(post("/api/v1/oreums/{oreumId}/location-challenges", oreumId)
                        .session(session)
                        .header("X-Demo-User", "spoofed-user")
                        .header("X-Demo-Role", "admin"))
                .andExpect(status().isOk())
                .andReturn();
        var nonce = objectMapper.readTree(response.getResponse().getContentAsString()).required("nonce").asText();

        assertThat(challenges.findByNonceHashAndUserRef(sha256(nonce), "session-member")).isPresent();
        assertThat(challenges.findByNonceHashAndUserRef(sha256(nonce), "spoofed-user")).isEmpty();
    }

    @Test
    void memberSessionCannotEscalateToAdminWithASpoofedDemoRoleHeader() throws Exception {
        var session = new MockHttpSession();
        session.setAttribute(AuthenticationService.SESSION_USER_REF, "session-member");
        session.setAttribute(AuthenticationService.SESSION_ROLE, "MEMBER");

        mockMvc.perform(get("/api/v1/admin/verifications")
                        .session(session)
                        .header("X-Demo-Role", "admin"))
                .andExpect(status().isForbidden());
    }

    @Test
    void memberSessionCannotEscalateToAdminWithAForgedSessionRole() throws Exception {
        var session = new MockHttpSession();
        session.setAttribute(AuthenticationService.SESSION_USER_REF, "session-member");
        session.setAttribute(AuthenticationService.SESSION_ROLE, "ADMIN");

        mockMvc.perform(get("/api/v1/admin/verifications").session(session))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/oreums").session(session))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/members").session(session))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/verifications/{verificationId}/audit", UUID.randomUUID()).session(session))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/verifications/{verificationId}/photos", UUID.randomUUID()).session(session))
                .andExpect(status().isForbidden());
    }

    @Test
    void withdrawnMemberSessionCannotUseProtectedLocationEndpoints() throws Exception {
        var session = new MockHttpSession();
        session.setAttribute(AuthenticationService.SESSION_USER_REF, "session-member");
        session.setAttribute(AuthenticationService.SESSION_ROLE, "MEMBER");
        var member = members.findByUserRef("session-member").orElseThrow();
        member.withdraw(Instant.now());
        members.save(member);

        mockMvc.perform(post("/api/v1/oreums/{oreumId}/location-challenges", oreumId).session(session))
                .andExpect(status().isUnauthorized());
    }

    private static String sha256(String value) {
        try {
            return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
