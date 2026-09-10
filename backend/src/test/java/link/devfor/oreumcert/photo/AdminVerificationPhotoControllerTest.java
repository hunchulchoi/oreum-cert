package link.devfor.oreumcert.photo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.UUID;
import link.devfor.oreumcert.auth.CurrentActor;
import link.devfor.oreumcert.member.MemberRole;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class AdminVerificationPhotoControllerTest {
    @Test
    void returnsPrivateThumbnailEvidenceOnlyToAnAdministrator() {
        var review = mock(VerificationPhotoReviewService.class);
        var verificationId = UUID.randomUUID();
        var item = new VerificationPhotoReviewService.Item(UUID.randomUUID(), "image/png", "https://storage.example/thumb");
        when(review.items(verificationId)).thenReturn(List.of(item));
        var controller = new AdminVerificationPhotoController(review);

        assertThat(controller.items(admin(), verificationId)).containsExactly(item);
    }

    @Test
    void refusesPrivateEvidenceToMembers() {
        var controller = new AdminVerificationPhotoController(mock(VerificationPhotoReviewService.class));

        assertThatThrownBy(() -> controller.items(member(), UUID.randomUUID()))
                .isInstanceOf(ResponseStatusException.class);
    }
    private static CurrentActor admin() { return new CurrentActor("admin", MemberRole.ADMIN, false); }
    private static CurrentActor member() { return new CurrentActor("starter", MemberRole.MEMBER, false); }
}
