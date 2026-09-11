package link.devfor.oreumcert.oreum;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/oreums")
public class OreumController {
    private final OreumRepository oreums;
    private final VerificationPointRepository verificationPoints;

    public OreumController(OreumRepository oreums, VerificationPointRepository verificationPoints) {
        this.oreums = oreums;
        this.verificationPoints = verificationPoints;
    }

    @GetMapping
    public OreumPage list(
            @RequestParam(required = false) String query,
            @RequestParam(required = false) String region,
            @RequestParam(required = false) String difficulty,
            @RequestParam(required = false) String theme,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) int size
    ) {
        var pageable = PageRequest.of(page, size,
                Sort.by(Sort.Order.asc("featuredRank"), Sort.Order.asc("name")));
        var result = oreums.findAll(filters(blankToNull(query), blankToNull(region),
                blankToNull(difficulty), blankToNull(theme)), pageable);
        return new OreumPage(result.map(OreumSummary::from).getContent(), page, size,
                result.getTotalElements(), result.getTotalPages());
    }

    @GetMapping("/{oreumId}")
    public OreumDetail detail(@PathVariable UUID oreumId) {
        var oreum = oreums.findByIdAndStatus(oreumId, OreumStatus.ACTIVE)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "오름을 찾을 수 없습니다."));
        var point = verificationPoints.findByOreumIdAndActiveTrue(oreumId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "활성 인증지점이 없습니다."));
        return OreumDetail.from(oreum, point);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static Specification<Oreum> filters(String query, String region, String difficulty, String theme) {
        return (root, ignored, criteriaBuilder) -> {
            var predicates = new ArrayList<Predicate>();
            predicates.add(criteriaBuilder.equal(root.get("status"), OreumStatus.ACTIVE));
            if (query != null) {
                String pattern = "%" + query.toLowerCase(Locale.ROOT) + "%";
                predicates.add(criteriaBuilder.or(
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("name")), pattern),
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("summary")), pattern)
                ));
            }
            if (region != null) predicates.add(criteriaBuilder.equal(root.get("region"), region));
            if (difficulty != null) predicates.add(criteriaBuilder.equal(root.get("difficulty"), difficulty));
            if (theme != null) predicates.add(criteriaBuilder.equal(root.get("theme"), theme));
            return criteriaBuilder.and(predicates.toArray(Predicate[]::new));
        };
    }

    public record OreumPage(List<OreumSummary> items, int page, int size, long totalItems, int totalPages) {}

    public record OreumSummary(UUID id, String slug, String name, String region, String difficulty,
                               String theme, String summary, int altitudeMeters, boolean synthetic) {
        static OreumSummary from(Oreum oreum) {
            return new OreumSummary(oreum.getId(), oreum.getSlug(), oreum.getName(), oreum.getRegion(),
                    oreum.getDifficulty(), oreum.getTheme(), oreum.getSummary(), oreum.getAltitudeMeters(),
                    oreum.isSynthetic());
        }
    }

    public record OreumDetail(OreumSummary oreum, VerificationPolicy verificationPolicy, MapLocation mapLocation) {
        static OreumDetail from(Oreum oreum, VerificationPoint point) {
        return new OreumDetail(OreumSummary.from(oreum), new VerificationPolicy(
                    point.getId(), point.getLabel(), point.getRadiusMeters(), point.getPolicyVersion()),
                    new MapLocation(point.latitude(), point.longitude(), point.getLabel(), point.getRadiusMeters()));
        }
    }

    public record VerificationPolicy(UUID pointId, String label, int radiusMeters, int policyVersion) {}
    public record MapLocation(double latitude, double longitude, String label, int radiusMeters) {}
}
