package link.devfor.oreumcert.member;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.time.Instant;
import java.util.Optional;
import javax.imageio.ImageIO;
import link.devfor.oreumcert.photo.MinioPrivatePhotoStorage;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class MemberAvatarServiceTest {
    @Test
    void storesSanitizedAvatarAndReplacesThePreviousObject() throws Exception {
        var members = mock(MemberRepository.class);
        var storage = mock(MinioPrivatePhotoStorage.class);
        var member = Member.active("starter", Instant.EPOCH);
        member.updateAvatar("private/avatars/starter/old.png", "image/png", Instant.EPOCH);
        when(members.findByUserRef("starter")).thenReturn(Optional.of(member));
        var service = new MemberAvatarService(members, storage);

        service.upload("starter", "image/png", png(), Instant.EPOCH.plusSeconds(1));

        verify(storage).put(argThat(key -> key.startsWith("private/avatars/starter/") && key.endsWith(".png")),
                eq("image/png"), anyLong(), any());
        assertThat(member.getAvatarObjectKey()).startsWith("private/avatars/starter/");
        assertThat(member.getAvatarContentType()).isEqualTo("image/png");
        verify(storage).delete("private/avatars/starter/old.png");
    }

    @Test
    void refusesAFileWhoseDeclaredTypeDoesNotMatchItsImageData() throws Exception {
        var members = mock(MemberRepository.class);
        var storage = mock(MinioPrivatePhotoStorage.class);
        var member = Member.active("starter", Instant.EPOCH);
        when(members.findByUserRef("starter")).thenReturn(Optional.of(member));
        var service = new MemberAvatarService(members, storage);

        assertThatThrownBy(() -> service.upload("starter", "image/jpeg", png(), Instant.EPOCH))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("실제 파일 형식");
        verify(storage, never()).put(any(), any(), anyLong(), any());
        assertThat(member.hasAvatar()).isFalse();
    }

    @Test
    void refusesUnsupportedImageTypesBeforeCallingStorage() {
        var members = mock(MemberRepository.class);
        var storage = mock(MinioPrivatePhotoStorage.class);
        var member = Member.active("starter", Instant.EPOCH);
        when(members.findByUserRef("starter")).thenReturn(Optional.of(member));
        var service = new MemberAvatarService(members, storage);

        assertThatThrownBy(() -> service.upload("starter", "image/gif", new byte[] {71, 73, 70}, Instant.EPOCH))
                .isInstanceOf(IllegalArgumentException.class);
        verify(storage, never()).put(any(), any(), anyLong(), any());
    }

    @Test
    void issuesShortLivedAccessLinkForTheStoredAvatar() {
        var members = mock(MemberRepository.class);
        var storage = mock(MinioPrivatePhotoStorage.class);
        var member = Member.active("starter", Instant.EPOCH);
        member.updateAvatar("private/avatars/starter/a.png", "image/png", Instant.EPOCH);
        when(members.findByUserRef("starter")).thenReturn(Optional.of(member));
        when(storage.readUrl(eq("private/avatars/starter/a.png"), any())).thenReturn("https://storage.example/signed");
        var service = new MemberAvatarService(members, storage);

        assertThat(service.accessLink("starter")).isEqualTo("https://storage.example/signed");
        verify(storage).readUrl(eq("private/avatars/starter/a.png"), eq(java.time.Duration.ofSeconds(120)));
    }

    @Test
    void reportsNotFoundWhenNoAvatarIsRegistered() {
        var members = mock(MemberRepository.class);
        var member = Member.active("starter", Instant.EPOCH);
        when(members.findByUserRef("starter")).thenReturn(Optional.of(member));
        var service = new MemberAvatarService(members, mock(MinioPrivatePhotoStorage.class));

        assertThatThrownBy(() -> service.accessLink("starter"))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(error -> assertThat(((ResponseStatusException) error).getStatusCode())
                        .isEqualTo(HttpStatus.NOT_FOUND));
    }

    @Test
    void removesTheStoredObjectAndClearsTheMemberAvatar() {
        var members = mock(MemberRepository.class);
        var storage = mock(MinioPrivatePhotoStorage.class);
        var member = Member.active("starter", Instant.EPOCH);
        member.updateAvatar("private/avatars/starter/a.png", "image/png", Instant.EPOCH);
        when(members.findByUserRef("starter")).thenReturn(Optional.of(member));
        var service = new MemberAvatarService(members, storage);

        service.remove("starter", Instant.EPOCH.plusSeconds(1));

        verify(storage).delete("private/avatars/starter/a.png");
        assertThat(member.hasAvatar()).isFalse();
    }

    @Test
    void propagatesStorageDeleteFailureWhenReplacingAnAvatar() throws Exception {
        var members = mock(MemberRepository.class);
        var storage = mock(MinioPrivatePhotoStorage.class);
        var member = Member.active("starter", Instant.EPOCH);
        member.updateAvatar("private/avatars/starter/old.png", "image/png", Instant.EPOCH);
        when(members.findByUserRef("starter")).thenReturn(Optional.of(member));
        org.mockito.Mockito.doThrow(new IllegalStateException("minio unavailable"))
                .when(storage).delete("private/avatars/starter/old.png");
        var service = new MemberAvatarService(members, storage);

        assertThatThrownBy(() -> service.upload("starter", "image/png", png(), Instant.EPOCH))
                .isInstanceOf(IllegalStateException.class);

        var deleted = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(storage, org.mockito.Mockito.times(2)).delete(deleted.capture());
        assertThat(deleted.getAllValues().get(0)).isEqualTo("private/avatars/starter/old.png");
        assertThat(deleted.getAllValues().get(1)).startsWith("private/avatars/starter/")
                .isNotEqualTo("private/avatars/starter/old.png");
    }

    @Test
    void propagatesStorageDeleteFailureWhenRemovingAnAvatar() {
        var members = mock(MemberRepository.class);
        var storage = mock(MinioPrivatePhotoStorage.class);
        var member = Member.active("starter", Instant.EPOCH);
        member.updateAvatar("private/avatars/starter/a.png", "image/png", Instant.EPOCH);
        when(members.findByUserRef("starter")).thenReturn(Optional.of(member));
        org.mockito.Mockito.doThrow(new IllegalStateException("minio unavailable"))
                .when(storage).delete("private/avatars/starter/a.png");
        var service = new MemberAvatarService(members, storage);

        assertThatThrownBy(() -> service.remove("starter", Instant.EPOCH))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void requiresAnExistingMember() {
        var members = mock(MemberRepository.class);
        var service = new MemberAvatarService(members, mock(MinioPrivatePhotoStorage.class));

        assertThatThrownBy(() -> service.accessLink("ghost"))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(error -> assertThat(((ResponseStatusException) error).getStatusCode())
                        .isEqualTo(HttpStatus.UNAUTHORIZED));
    }

    private static byte[] png() throws Exception {
        var image = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB), "png", image);
        return image.toByteArray();
    }
}
