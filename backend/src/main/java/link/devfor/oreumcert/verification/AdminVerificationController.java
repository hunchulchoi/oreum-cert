package link.devfor.oreumcert.verification;

import java.util.List;
import link.devfor.oreumcert.auth.CurrentActor;
import link.devfor.oreumcert.auth.CurrentActorArgument;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/admin/verifications")
public class AdminVerificationController {
    private final VerificationReviewQueueService queue;

    public AdminVerificationController(VerificationReviewQueueService queue) {
        this.queue = queue;
    }

    @GetMapping
    public List<VerificationReviewQueueService.Item> items(
            @CurrentActorArgument CurrentActor actor,
            @RequestParam(defaultValue = "REVIEW_PENDING") VerificationStatus status) {
        if (!actor.isAdmin()) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "관리자만 검토 큐를 조회할 수 있습니다.");
        return queue.items(status);
    }
}
