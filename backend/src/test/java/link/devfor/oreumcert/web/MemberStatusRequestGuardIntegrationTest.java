package link.devfor.oreumcert.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.UUID;
import link.devfor.oreumcert.member.Member;
import link.devfor.oreumcert.member.MemberRepository;
import link.devfor.oreumcert.member.MemberRole;
import link.devfor.oreumcert.auth.AuthenticationService;
import link.devfor.oreumcert.oreum.Oreum;
import link.devfor.oreumcert.oreum.OreumRepository;
import link.devfor.oreumcert.oreum.OreumStatus;
import link.devfor.oreumcert.oreum.VerificationPoint;
import link.devfor.oreumcert.oreum.VerificationPointRepository;
import link.devfor.oreumcert.photo.PhotoRecord;
import link.devfor.oreumcert.photo.PhotoRecordRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.mock.web.MockHttpSession;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class MemberStatusRequestGuardIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MemberRepository memberRepository;

    @Autowired
    private OreumRepository oreumRepository;

    @Autowired
    private VerificationPointRepository pointRepository;

    @Autowired
    private PhotoRecordRepository photoRepository;

    private UUID oreumId;

    @BeforeEach
    void setUp() {
        photoRepository.deleteAll();
        memberRepository.deleteAll();
        memberRepository.save(Member.active("starter", Instant.now()));
        memberRepository.save(Member.administrator("admin", Instant.now()));
        memberRepository.save(Member.suspended("suspended-user", "테스트 사유: 위치 부정 조작", Instant.now()));

        var id = UUID.randomUUID();
        var oreum = oreumRepository.save(new Oreum(
                id, "darangshi-test", "다랑쉬오름", "구좌읍", "중급", "분화구",
                "요약", 382, 1, true, OreumStatus.ACTIVE
        ));
        oreumId = oreum.getId();
        pointRepository.save(VerificationPoint.create(
                UUID.randomUUID(), oreum, "정상 표석", 33.52, 126.83, 100, 1
        ));
    }

    @Test
    @DisplayName("정지 회원도 위치 챌린지를 발급받을 수 있다")
    void allowsSuspendedMemberOnLocationChallengeIssue() throws Exception {
        mockMvc.perform(post("/api/v1/oreums/{oreumId}/location-challenges", oreumId)
                .session(session("suspended-user", MemberRole.MEMBER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.nonce").isNotEmpty());
    }

    @Test
    @DisplayName("정지 회원도 발급받은 챌린지로 위치 판정(decide)을 완료할 수 있다")
    void allowsSuspendedMemberToCompleteLocationDecision() throws Exception {
        var issued = mockMvc.perform(post("/api/v1/oreums/{oreumId}/location-challenges", oreumId)
                        .session(session("suspended-user", MemberRole.MEMBER)))
                .andExpect(status().isOk())
                .andReturn();
        var nonce = new ObjectMapper().readTree(issued.getResponse().getContentAsString())
                .required("nonce").asText();
        var body = """
                {
                    "nonce": "%s",
                    "latitude": 33.52,
                    "longitude": 126.83,
                    "accuracyMeters": 10.0,
                    "measuredAt": "%s"
                }
                """.formatted(nonce, Instant.now());

        mockMvc.perform(post("/api/v1/location-decisions")
                        .session(session("suspended-user", MemberRole.MEMBER))
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verdict").value("QUALIFIED"));
    }

    @Test
    @DisplayName("정지 회원이 인증 생성을 요청하면 403 FORBIDDEN과 MEMBER_SUSPENDED가 반환된다")
    void blocksSuspendedMemberOnVerificationCreation() throws Exception {
        mockMvc.perform(post("/api/v1/oreums/{oreumId}/verifications", oreumId)
                        .session(session("suspended-user", MemberRole.MEMBER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("MEMBER_SUSPENDED"));
    }

    @Test
    @DisplayName("정지 회원이 사진 업로드를 요청하면 403 FORBIDDEN과 MEMBER_SUSPENDED가 반환된다")
    void blocksSuspendedMemberOnPhotoUpload() throws Exception {
        mockMvc.perform(post("/api/v1/verifications/{verificationId}/photos", UUID.randomUUID())
                        .session(session("suspended-user", MemberRole.MEMBER))
                        .contentType(MediaType.MULTIPART_FORM_DATA))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("MEMBER_SUSPENDED"));
    }

    @Test
    @DisplayName("정지 회원도 본인이 기존에 제출한 사진의 접근 링크를 받을 수 있다")
    void allowsSuspendedMemberOnOwnedPhotoAccessLink() throws Exception {
        var verificationId = UUID.randomUUID();
        var photo = photoRepository.save(PhotoRecord.create(
                "suspended-user", verificationId, "photos/suspended-user/owned.webp",
                "image/webp", 1024, Instant.now()
        ));

        mockMvc.perform(get("/api/v1/verifications/{verificationId}/photos/{photoId}/access-link",
                        verificationId, photo.getId())
                        .session(session("suspended-user", MemberRole.MEMBER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.url").isNotEmpty());
    }

    @Test
    @DisplayName("ADMIN 세션의 요청은 정지 여부 검사 없이 통과한다")
    void adminReviewEndpointsAreNotBlocked() throws Exception {
        mockMvc.perform(get("/api/v1/admin/verifications")
                        .session(session("admin", MemberRole.ADMIN)))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/admin/members")
                        .session(session("admin", MemberRole.ADMIN)))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("관리자 회원 목록은 안전한 페이지 크기 범위를 벗어난 요청을 거절한다")
    void rejectsUnsafeMemberPageSize() throws Exception {
        mockMvc.perform(get("/api/v1/admin/members")
                        .session(session("admin", MemberRole.ADMIN))
                        .param("size", "51"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("활성 회원(starter)은 정상적으로 챌린지 발급을 요청할 수 있다")
    void allowsActiveMember() throws Exception {
        mockMvc.perform(post("/api/v1/oreums/{oreumId}/location-challenges", oreumId)
                        .session(session("starter", MemberRole.MEMBER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nonce").isNotEmpty());
    }
    private static MockHttpSession session(String userRef, MemberRole role) {
        var session = new MockHttpSession();
        session.setAttribute(AuthenticationService.SESSION_USER_REF, userRef);
        session.setAttribute(AuthenticationService.SESSION_ROLE, role.name());
        return session;
    }
}
