package link.devfor.oreumcert.oreum;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/admin/oreums")
public class AdminOreumController {
    private final AdminOreumService oreums;

    public AdminOreumController(AdminOreumService oreums) {
        this.oreums = oreums;
    }

    @GetMapping
    public OreumPage list(
            @RequestHeader(value = "X-Demo-Role", defaultValue = "member") String role,
            @RequestParam(required = false) OreumStatus status,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) int size) {
        requireAdmin(role);
        var result = oreums.list(status, PageRequest.of(page, size, Sort.by("name")));
        return new OreumPage(result.getContent(), page, size, result.getTotalElements(), result.getTotalPages());
    }

    @GetMapping("/{oreumId}")
    public AdminOreumService.AdminOreumDetail detail(
            @RequestHeader(value = "X-Demo-Role", defaultValue = "member") String role,
            @PathVariable UUID oreumId) {
        requireAdmin(role);
        return oreums.detail(oreumId);
    }

    @PostMapping
    public AdminOreumService.AdminOreumDetail create(
            @RequestHeader(value = "X-Demo-Role", defaultValue = "member") String role,
            @Valid @RequestBody CreateRequest request) {
        requireAdmin(role);
        return oreums.create(request.toCommand());
    }

    @PutMapping("/{oreumId}")
    public AdminOreumService.AdminOreumDetail updateMetadata(
            @RequestHeader(value = "X-Demo-Role", defaultValue = "member") String role,
            @PathVariable UUID oreumId,
            @Valid @RequestBody UpdateRequest request) {
        requireAdmin(role);
        return oreums.updateMetadata(oreumId, request.toCommand());
    }

    @PutMapping("/{oreumId}/verification-point")
    public AdminOreumService.AdminVerificationPointView updateVerificationPoint(
            @RequestHeader(value = "X-Demo-Role", defaultValue = "member") String role,
            @PathVariable UUID oreumId,
            @Valid @RequestBody VerificationPointRequest request) {
        requireAdmin(role);
        return oreums.updateVerificationPoint(oreumId, request.toCommand());
    }

    @PatchMapping("/{oreumId}/status")
    public void changeStatus(
            @RequestHeader(value = "X-Demo-Role", defaultValue = "member") String role,
            @PathVariable UUID oreumId,
            @Valid @RequestBody StatusChangeRequest request) {
        requireAdmin(role);
        oreums.changeStatus(oreumId, request.status());
    }

    @DeleteMapping("/{oreumId}")
    public void delete(
            @RequestHeader(value = "X-Demo-Role", defaultValue = "member") String role,
            @PathVariable UUID oreumId) {
        requireAdmin(role);
        oreums.delete(oreumId);
    }

    private static void requireAdmin(String role) {
        if (!"admin".equals(role)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "관리자만 오름을 관리할 수 있습니다.");
        }
    }

    public record OreumPage(List<AdminOreumService.AdminOreumItem> items, int page, int size,
                            long totalItems, int totalPages) {}

    public record CreateRequest(
            @NotBlank @Size(max = 80) String slug,
            @NotBlank @Size(max = 120) String name,
            @NotBlank @Size(max = 40) String region,
            @NotBlank @Size(max = 20) String difficulty,
            @NotBlank @Size(max = 40) String theme,
            @NotBlank @Size(max = 500) String summary,
            @PositiveOrZero int altitudeMeters,
            @PositiveOrZero Integer featuredRank,
            @NotBlank @Size(max = 120) String pointLabel,
            @DecimalMin("-90.0") @DecimalMax("90.0") double latitude,
            @DecimalMin("-180.0") @DecimalMax("180.0") double longitude,
            @Min(10) @Max(1000) int radiusMeters) {
        AdminOreumService.CreateOreumCommand toCommand() {
            return new AdminOreumService.CreateOreumCommand(slug, name, region, difficulty, theme, summary,
                    altitudeMeters, featuredRank, pointLabel, latitude, longitude, radiusMeters);
        }
    }

    public record UpdateRequest(
            @NotBlank @Size(max = 120) String name,
            @NotBlank @Size(max = 40) String region,
            @NotBlank @Size(max = 20) String difficulty,
            @NotBlank @Size(max = 40) String theme,
            @NotBlank @Size(max = 500) String summary,
            @PositiveOrZero int altitudeMeters,
            @PositiveOrZero Integer featuredRank) {
        AdminOreumService.UpdateOreumCommand toCommand() {
            return new AdminOreumService.UpdateOreumCommand(name, region, difficulty, theme, summary,
                    altitudeMeters, featuredRank);
        }
    }

    public record VerificationPointRequest(
            @NotBlank @Size(max = 120) String label,
            @DecimalMin("-90.0") @DecimalMax("90.0") double latitude,
            @DecimalMin("-180.0") @DecimalMax("180.0") double longitude,
            @Min(10) @Max(1000) int radiusMeters) {
        AdminOreumService.UpdateVerificationPointCommand toCommand() {
            return new AdminOreumService.UpdateVerificationPointCommand(label, latitude, longitude, radiusMeters);
        }
    }

    public record StatusChangeRequest(@NotNull OreumStatus status) {}
}
