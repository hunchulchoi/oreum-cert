package link.devfor.oreumcert.location;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;
import link.devfor.oreumcert.location.LocationChallengeService.DecisionRequest;
import link.devfor.oreumcert.location.LocationChallengeService.IssuedChallenge;
import link.devfor.oreumcert.auth.CurrentActor;
import link.devfor.oreumcert.auth.CurrentActorArgument;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.validation.annotation.Validated;

@RestController
@RequestMapping("/api/v1")
@Validated
public class LocationController {
    private final LocationChallengeService service;

    public LocationController(LocationChallengeService service) {
        this.service = service;
    }

    @PostMapping("/oreums/{oreumId}/location-challenges")
    public IssuedChallenge issue(
            @CurrentActorArgument CurrentActor actor,
            @PathVariable UUID oreumId
    ) {
        return service.issue(actor.userRef(), oreumId);
    }

    @PostMapping("/location-decisions")
    public LocationDecision decide(
            @CurrentActorArgument CurrentActor actor,
            @RequestHeader("Idempotency-Key") @NotBlank @Size(max = 120) String idempotencyKey,
            @Valid @RequestBody LocationDecisionRequest request
    ) {
        return service.evaluate(actor.userRef(), idempotencyKey,
                new DecisionRequest(request.nonce(), request.latitude(), request.longitude(),
                        request.accuracyMeters(), request.measuredAt()));
    }

    public record LocationDecisionRequest(
            @NotBlank String nonce,
            @DecimalMin("-90.0") @DecimalMax("90.0") double latitude,
            @DecimalMin("-180.0") @DecimalMax("180.0") double longitude,
            @PositiveOrZero double accuracyMeters,
            @NotNull Instant measuredAt
    ) {}
}
