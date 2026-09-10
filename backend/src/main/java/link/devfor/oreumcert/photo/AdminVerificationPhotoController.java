package link.devfor.oreumcert.photo;

import java.util.List;
import java.util.UUID;
import link.devfor.oreumcert.auth.CurrentActor;
import link.devfor.oreumcert.auth.CurrentActorArgument;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/admin/verifications/{verificationId}/photos")
public class AdminVerificationPhotoController {
    private final VerificationPhotoReviewService review;

    public AdminVerificationPhotoController(VerificationPhotoReviewService review) {
        this.review = review;
    }

    @GetMapping
    public List<VerificationPhotoReviewService.Item> items(
            @CurrentActorArgument CurrentActor actor,
            @PathVariable UUID verificationId) {
        if (!actor.isAdmin()) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "관리자만 사진 증빙을 조회할 수 있습니다.");
        return review.items(verificationId);
    }
}
