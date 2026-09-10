package link.devfor.oreumcert.verification;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/admin/verifications")
public class AdminVerificationDecisionController {
    private static final Set<VerificationStatus> REVIEW_DECISIONS = Set.of(
            VerificationStatus.APPROVED,
            VerificationStatus.REJECTED,
            VerificationStatus.REVIEW_PENDING
    );

    private final VerificationWorkflowService workflow;

    public AdminVerificationDecisionController(VerificationWorkflowService workflow) {
        this.workflow = workflow;
    }

    @PostMapping("/{verificationId}/decision")
    public DecisionResponse decide(
            @RequestHeader(value = "X-Demo-Role", defaultValue = "member") String role,
            @RequestHeader(value = "X-Demo-User", defaultValue = "admin") String reviewerRef,
            @PathVariable UUID verificationId,
            @Valid @RequestBody DecisionRequest request
    ) {
        if (!"admin".equals(role)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "관리자만 인증 판정을 실행할 수 있습니다.");
        }
        if (!REVIEW_DECISIONS.contains(request.status())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "관리자 판정은 승인, 반려 또는 재심사 요청만 가능합니다.");
        }

        var record = workflow.transition(verificationId, request.status(), reviewerRef, request.reason(), Instant.now());
        return new DecisionResponse(record.getStatus());
    }

    public record DecisionRequest(@NotNull VerificationStatus status, @NotBlank String reason) {}
    public record DecisionResponse(VerificationStatus status) {}
}
