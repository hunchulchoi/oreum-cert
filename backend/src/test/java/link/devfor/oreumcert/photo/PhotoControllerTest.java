package link.devfor.oreumcert.photo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import link.devfor.oreumcert.verification.VerificationUploadAuthorization;
import java.util.List;
import java.util.UUID;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

class PhotoControllerTest {
    @Test
    void acceptsMultipartBatchAndReturnsUploadedCount() throws Exception {
        var controller = new PhotoController(mock(PhotoUploadService.class), mock(PhotoAccessService.class), mock(VerificationUploadAuthorization.class));
        var image = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB), "png", image);
        var file = new MockMultipartFile("files", "trail.png", "image/png", image.toByteArray());
        assertThat(controller.upload("starter", UUID.randomUUID(), List.of(file), 1).uploadedCount()).isEqualTo(1);
    }

    @Test
    void rejectsAFileWhoseDeclaredTypeDoesNotMatchItsImageData() throws Exception {
        var controller = new PhotoController(mock(PhotoUploadService.class), mock(PhotoAccessService.class), mock(VerificationUploadAuthorization.class));
        var image = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB), "png", image);
        var file = new MockMultipartFile("files", "trail.jpg", "image/jpeg", image.toByteArray());

        assertThatThrownBy(() -> controller.upload("starter", UUID.randomUUID(), List.of(file), 1))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("실제 파일 형식");
    }

    @Test
    void returnsPrivateAccessLinkFromAccessService() {
        var access = mock(PhotoAccessService.class);
        var verificationId = UUID.randomUUID();
        var photoId = UUID.randomUUID();
        when(access.link(photoId, verificationId, "starter", false)).thenReturn("https://storage.example/signed");
        var controller = new PhotoController(mock(PhotoUploadService.class), access, mock(VerificationUploadAuthorization.class));

        assertThat(controller.accessLink("starter", "member", verificationId, photoId).url())
                .isEqualTo("https://storage.example/signed");
    }
}
