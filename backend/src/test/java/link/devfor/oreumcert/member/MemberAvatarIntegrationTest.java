package link.devfor.oreumcert.member;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import javax.imageio.ImageIO;
import link.devfor.oreumcert.photo.MinioPrivatePhotoStorage;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(MemberAvatarIntegrationTest.AvatarStorageConfiguration.class)
class MemberAvatarIntegrationTest {
    @Autowired private MockMvc mockMvc;
    @Autowired private MinioPrivatePhotoStorage storage;
    @Autowired private MemberRepository members;
    @Autowired private link.devfor.oreumcert.auth.ExternalIdentityRepository identities;

    @Test
    void registersNicknameAndAvatarPhotoAfterLogin() throws Exception {
        var session = new MockHttpSession();
        mockMvc.perform(post("/api/v1/auth/mock/login").session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"provider\":\"DEMO\",\"providerSubject\":\"avatar-onboarding\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasAvatar").value(false));

        mockMvc.perform(multipart("/api/v1/me/avatar")
                        .file(new MockMultipartFile("file", "me.png", "image/png", png()))
                        .session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasAvatar").value(true));

        when(storage.readUrl(org.mockito.ArgumentMatchers.startsWith("private/avatars/"), any()))
                .thenReturn("https://storage.example/avatar-signed");
        mockMvc.perform(get("/api/v1/me/avatar/access-link").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.url").value("https://storage.example/avatar-signed"));

        mockMvc.perform(delete("/api/v1/me/avatar").session(session))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/me/profile").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasAvatar").value(false));
        mockMvc.perform(get("/api/v1/me/avatar/access-link").session(session))
                .andExpect(status().isNotFound());
    }

    @Test
    void replacesTheStoredAvatarObjectWhenUploadingAgain() throws Exception {
        var session = new MockHttpSession();
        mockMvc.perform(post("/api/v1/auth/mock/login").session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"provider\":\"DEMO\",\"providerSubject\":\"avatar-replace\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(multipart("/api/v1/me/avatar")
                        .file(new MockMultipartFile("file", "first.png", "image/png", png()))
                        .session(session))
                .andExpect(status().isOk());
        var firstKey = org.mockito.Mockito.mockingDetails(storage).getInvocations().stream()
                .filter(invocation -> invocation.getMethod().getName().equals("put"))
                .map(invocation -> (String) invocation.getArgument(0))
                .reduce((a, b) -> b).orElseThrow();

        mockMvc.perform(multipart("/api/v1/me/avatar")
                        .file(new MockMultipartFile("file", "second.png", "image/png", png()))
                        .session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasAvatar").value(true));

        verify(storage).delete(eq(firstKey));
    }

    @Test
    void rejectsAvatarUploadWithoutASession() throws Exception {
        mockMvc.perform(multipart("/api/v1/me/avatar")
                        .file(new MockMultipartFile("file", "me.png", "image/png", png())))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsAvatarUploadForASuspendedMember() throws Exception {
        var now = java.time.Instant.now();
        members.save(Member.suspended("suspended-avatar", "부정 이용", now));
        identities.save(link.devfor.oreumcert.auth.ExternalIdentity.link(
                link.devfor.oreumcert.auth.AuthProvider.DEMO, "suspended-avatar-subject", "suspended-avatar", now));
        var session = new MockHttpSession();
        mockMvc.perform(post("/api/v1/auth/mock/login").session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"provider\":\"DEMO\",\"providerSubject\":\"suspended-avatar-subject\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(multipart("/api/v1/me/avatar")
                        .file(new MockMultipartFile("file", "me.png", "image/png", png()))
                        .session(session))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("MEMBER_SUSPENDED"));
    }

    private static byte[] png() throws Exception {
        var image = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB), "png", image);
        return image.toByteArray();
    }

    @TestConfiguration
    static class AvatarStorageConfiguration {
        @Bean
        @Primary
        MinioPrivatePhotoStorage avatarStorage() {
            return mock(MinioPrivatePhotoStorage.class);
        }
    }
}
