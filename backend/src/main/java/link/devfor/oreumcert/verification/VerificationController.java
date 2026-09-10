package link.devfor.oreumcert.verification;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.UUID;
import link.devfor.oreumcert.progress.ProgressService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1")
public class VerificationController {
    private final VerificationCreationService creation;
    private final VerificationWorkflowService workflow;
    private final VerificationRecordQueryService query;
    private final ProgressService progress;
    public VerificationController(VerificationCreationService creation, VerificationWorkflowService workflow,
                                  VerificationRecordQueryService query, ProgressService progress) {
        this.creation = creation;
        this.workflow = workflow;
        this.query = query;
        this.progress = progress;
    }

    @GetMapping("/me/verifications")
    public java.util.List<VerificationRecordQueryService.Summary> mine(
            @RequestHeader(value = "X-Demo-User", defaultValue = "starter") String userRef) {
        return query.mine(userRef);
    }

    @GetMapping("/me/progress")
    public ProgressService.Snapshot progress(@RequestHeader(value = "X-Demo-User", defaultValue = "starter") String userRef) {
        return progress.snapshot(userRef);
    }

    @PostMapping("/oreums/{oreumId}/verifications")
    public CreationResponse create(@RequestHeader(value = "X-Demo-User", defaultValue = "starter") String userRef,
                                   @PathVariable UUID oreumId,
                                   @RequestBody(required = false) CreationRequest request) {
        var record = creation.create(userRef, oreumId, request == null ? null : request.locationChallengeId(), Instant.now());
        return new CreationResponse(record.getId(), record.getStatus());
    }

    @PostMapping("/verifications/{verificationId}/status")
    public TransitionResponse transition(@RequestHeader(value = "X-Demo-User", defaultValue = "starter") String actorRef,
                                         @RequestHeader(value = "X-Demo-Role", defaultValue = "member") String role,
                                         @PathVariable UUID verificationId, @Valid @RequestBody TransitionRequest request) {
        if (!"admin".equals(role)) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "관리자만 검토 상태를 변경할 수 있습니다.");
        var record = workflow.transition(verificationId, request.status(), actorRef, request.reason(), Instant.now());
        return new TransitionResponse(record.getStatus());
    }
    public record TransitionRequest(@NotNull VerificationStatus status, @NotBlank String reason) {}
    public record TransitionResponse(VerificationStatus status) {}
    public record CreationResponse(UUID verificationId, VerificationStatus status) {}
    public record CreationRequest(UUID locationChallengeId) {}
}
