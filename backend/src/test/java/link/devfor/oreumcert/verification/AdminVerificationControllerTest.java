package link.devfor.oreumcert.verification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import link.devfor.oreumcert.auth.CurrentActor;
import link.devfor.oreumcert.member.MemberRole;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class AdminVerificationControllerTest {
    @Test
    void returnsReviewQueueOnlyToAdministrators() {
        var queue = mock(VerificationReviewQueueService.class);
        var item = new VerificationReviewQueueService.Item(UUID.randomUUID(), "starter", UUID.randomUUID(),
                VerificationStatus.REVIEW_PENDING, null, Instant.EPOCH, null,
                new VerificationReviewQueueService.DuplicatePhotoSummary(false, 0));
        when(queue.items(VerificationStatus.REVIEW_PENDING)).thenReturn(List.of(item));
        var controller = new AdminVerificationController(queue);

        assertThat(controller.items(admin(), VerificationStatus.REVIEW_PENDING)).containsExactly(item);
        verify(queue).items(VerificationStatus.REVIEW_PENDING);
    }

    @Test
    void refusesReviewQueueToMembers() {
        var controller = new AdminVerificationController(mock(VerificationReviewQueueService.class));

        assertThatThrownBy(() -> controller.items(member(), VerificationStatus.REVIEW_PENDING))
                .isInstanceOf(ResponseStatusException.class);
    }
    private static CurrentActor admin() { return new CurrentActor("admin", MemberRole.ADMIN, false); }
    private static CurrentActor member() { return new CurrentActor("starter", MemberRole.MEMBER, false); }
}
