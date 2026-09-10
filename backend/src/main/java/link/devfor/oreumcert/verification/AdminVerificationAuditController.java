package link.devfor.oreumcert.verification;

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
@RequestMapping("/api/v1/admin/verifications/{verificationId}/audit")
public class AdminVerificationAuditController {
    private final VerificationAuditQueryService query;

    public AdminVerificationAuditController(VerificationAuditQueryService query) {
        this.query = query;
    }

    @GetMapping
    public List<VerificationAuditQueryService.Entry> entries(
            @CurrentActorArgument CurrentActor actor,
            @PathVariable UUID verificationId) {
        if (!actor.isAdmin()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "관리자만 인증 감사 이력을 조회할 수 있습니다.");
        }
        return query.entries(verificationId);
    }
}
