package link.devfor.oreumcert.photo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import link.devfor.oreumcert.verification.VerificationRecord;
import link.devfor.oreumcert.verification.VerificationRecordRepository;
import link.devfor.oreumcert.verification.VerificationUploadAuthorization;
import link.devfor.oreumcert.verification.VerificationWorkflowService;
import link.devfor.oreumcert.verification.VerificationStatus;
import link.devfor.oreumcert.auth.CurrentActor;
import link.devfor.oreumcert.member.MemberRole;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

class PhotoControllerTest {
    @Test
    void acceptsMultipartBatchAndReturnsUploadedCount() throws Exception {
        var uploads = mock(PhotoUploadService.class);
        var workflow = mock(VerificationWorkflowService.class);
        var verificationId = UUID.randomUUID();
        var controller = new PhotoController(uploads, mock(PhotoAccessService.class), mock(VerificationUploadAuthorization.class), workflow);
        var image = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB), "png", image);
        var file = new MockMultipartFile("files", "trail.png", "image/png", image.toByteArray());
        assertThat(controller.upload(member(), verificationId, List.of(file), 1).uploadedCount()).isEqualTo(1);
        org.mockito.Mockito.verify(uploads).uploadBatch(org.mockito.ArgumentMatchers.eq("starter"),
                eq(verificationId), argThat(batch -> batch.size() == 1
                        && batch.getFirst().contentHash().equals(PhotoContentHash.sha256(image.toByteArray()))),
                eq(1), org.mockito.ArgumentMatchers.any());
        org.mockito.Mockito.verify(workflow).transition(org.mockito.ArgumentMatchers.eq(verificationId),
                org.mockito.ArgumentMatchers.eq(VerificationStatus.PROCESSING), org.mockito.ArgumentMatchers.eq("starter"),
                org.mockito.ArgumentMatchers.isNull(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void advancesStoredPhotosToReviewPendingInOrder() throws Exception {
        var workflow = mock(VerificationWorkflowService.class);
        var verificationId = UUID.randomUUID();
        var controller = new PhotoController(mock(PhotoUploadService.class), mock(PhotoAccessService.class), mock(VerificationUploadAuthorization.class), workflow);
        var image = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB), "png", image);
        var file = new MockMultipartFile("files", "trail.png", "image/png", image.toByteArray());

        controller.upload(member(), verificationId, List.of(file), 1);

        var ordered = inOrder(workflow);
        ordered.verify(workflow).transition(org.mockito.ArgumentMatchers.eq(verificationId),
                org.mockito.ArgumentMatchers.eq(VerificationStatus.PROCESSING), org.mockito.ArgumentMatchers.eq("starter"),
                org.mockito.ArgumentMatchers.isNull(), org.mockito.ArgumentMatchers.any());
        ordered.verify(workflow).transition(org.mockito.ArgumentMatchers.eq(verificationId),
                org.mockito.ArgumentMatchers.eq(VerificationStatus.REVIEW_PENDING), org.mockito.ArgumentMatchers.eq("starter"),
                org.mockito.ArgumentMatchers.isNull(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void returnsTheOriginalCountWithoutReuploadingAnEquivalentBatch() throws Exception {
        var uploads = mock(PhotoUploadService.class);
        var workflow = mock(VerificationWorkflowService.class);
        var verificationId = UUID.randomUUID();
        when(uploads.existingBatchCountIfEquivalent(org.mockito.ArgumentMatchers.eq(verificationId),
                org.mockito.ArgumentMatchers.anyList())).thenReturn(1);
        var controller = new PhotoController(uploads, mock(PhotoAccessService.class),
                mock(VerificationUploadAuthorization.class), workflow);
        var image = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB), "png", image);
        var file = new MockMultipartFile("files", "trail.png", "image/png", image.toByteArray());

        assertThat(controller.upload(member(), verificationId, List.of(file), 1).uploadedCount()).isEqualTo(1);

        org.mockito.Mockito.verify(uploads, org.mockito.Mockito.never()).uploadBatch(
                org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.anyList(), org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.any());
        org.mockito.Mockito.verifyNoInteractions(workflow);
    }

    @Test
    void rejectsAFileWhoseDeclaredTypeDoesNotMatchItsImageData() throws Exception {
        var controller = new PhotoController(mock(PhotoUploadService.class), mock(PhotoAccessService.class), mock(VerificationUploadAuthorization.class), mock(VerificationWorkflowService.class));
        var image = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB), "png", image);
        var file = new MockMultipartFile("files", "trail.jpg", "image/jpeg", image.toByteArray());

        assertThatThrownBy(() -> controller.upload(member(), UUID.randomUUID(), List.of(file), 1))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("실제 파일 형식");
    }

    @Test
    void returnsPrivateAccessLinkFromAccessService() {
        var access = mock(PhotoAccessService.class);
        var verificationId = UUID.randomUUID();
        var photoId = UUID.randomUUID();
        when(access.link(photoId, verificationId, "starter", false)).thenReturn("https://storage.example/signed");
        var controller = new PhotoController(mock(PhotoUploadService.class), access, mock(VerificationUploadAuthorization.class), mock(VerificationWorkflowService.class));

        assertThat(controller.accessLink(member(), verificationId, photoId).url())
                .isEqualTo("https://storage.example/signed");
    }

    @Test
    void returnsPrivateThumbnailAccessLinkFromAccessService() {
        var access = mock(PhotoAccessService.class);
        var verificationId = UUID.randomUUID();
        var photoId = UUID.randomUUID();
        when(access.thumbnailLink(photoId, verificationId, "starter", false)).thenReturn("https://storage.example/thumbnail-signed");
        var controller = new PhotoController(mock(PhotoUploadService.class), access, mock(VerificationUploadAuthorization.class), mock(VerificationWorkflowService.class));

        assertThat(controller.thumbnailAccessLink(member(), verificationId, photoId).url())
                .isEqualTo("https://storage.example/thumbnail-signed");
    }

    @Test
    void allowsIdempotentPhotoUploadRetryWhenVerificationIsAlreadyInReviewPending() throws Exception {
        var verificationRepo = mock(VerificationRecordRepository.class);
        var verificationId = UUID.randomUUID();
        var record = VerificationRecord.create("starter", UUID.randomUUID(), Instant.EPOCH);
        record.transitionTo(VerificationStatus.PROCESSING, null, Instant.EPOCH);
        record.transitionTo(VerificationStatus.REVIEW_PENDING, null, Instant.EPOCH);
        when(verificationRepo.findById(verificationId)).thenReturn(Optional.of(record));

        var authorization = new VerificationUploadAuthorization(verificationRepo,
                mock(link.devfor.oreumcert.location.LocationChallengeRepository.class));
        var uploads = mock(PhotoUploadService.class);
        when(uploads.existingBatchCountIfEquivalent(eq(verificationId), anyList())).thenReturn(1);

        var controller = new PhotoController(uploads, mock(PhotoAccessService.class), authorization, mock(VerificationWorkflowService.class));
        var image = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB), "png", image);
        var file = new MockMultipartFile("files", "trail.png", "image/png", image.toByteArray());

        var response = controller.upload(member(), verificationId, List.of(file), 1);
        assertThat(response.uploadedCount()).isEqualTo(1);
    }

    @Test
    void propagatesConflictWhenRetryHasDifferentPhotosForReviewPendingVerification() throws Exception {
        var verificationRepo = mock(VerificationRecordRepository.class);
        var verificationId = UUID.randomUUID();
        var record = VerificationRecord.create("starter", UUID.randomUUID(), Instant.EPOCH);
        record.transitionTo(VerificationStatus.PROCESSING, null, Instant.EPOCH);
        record.transitionTo(VerificationStatus.REVIEW_PENDING, null, Instant.EPOCH);
        when(verificationRepo.findById(verificationId)).thenReturn(Optional.of(record));

        var authorization = new VerificationUploadAuthorization(verificationRepo,
                mock(link.devfor.oreumcert.location.LocationChallengeRepository.class));
        var uploads = mock(PhotoUploadService.class);
        when(uploads.existingBatchCountIfEquivalent(eq(verificationId), anyList()))
                .thenThrow(new PhotoUploadConflictException());

        var controller = new PhotoController(uploads, mock(PhotoAccessService.class), authorization, mock(VerificationWorkflowService.class));
        var image = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB), "png", image);
        var file = new MockMultipartFile("files", "trail.png", "image/png", image.toByteArray());

        assertThatThrownBy(() -> controller.upload(member(), verificationId, List.of(file), 1))
                .isInstanceOf(PhotoUploadConflictException.class);
    }
    private static CurrentActor member() { return new CurrentActor("starter", MemberRole.MEMBER, false); }
}
