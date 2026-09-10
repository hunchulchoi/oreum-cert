package link.devfor.oreumcert.photo;

import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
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
            @RequestHeader(value = "X-Demo-Role", defaultValue = "member") String role,
            @PathVariable UUID verificationId) {
        if (!"admin".equals(role)) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "관리자만 사진 증빙을 조회할 수 있습니다.");
        return review.items(verificationId);
    }
}
