package link.devfor.oreumcert.oreum;

import java.util.List;
import java.util.UUID;
import link.devfor.oreumcert.location.LocationChallengeRepository;
import link.devfor.oreumcert.verification.VerificationRecordRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AdminOreumService {
    private final OreumRepository oreums;
    private final VerificationPointRepository verificationPoints;
    private final VerificationRecordRepository verifications;
    private final LocationChallengeRepository locationChallenges;
    private final OreumDeletionPolicy deletionPolicy;

    public AdminOreumService(OreumRepository oreums,
                             VerificationPointRepository verificationPoints,
                             VerificationRecordRepository verifications,
                             LocationChallengeRepository locationChallenges,
                             OreumDeletionPolicy deletionPolicy) {
        this.oreums = oreums;
        this.verificationPoints = verificationPoints;
        this.verifications = verifications;
        this.locationChallenges = locationChallenges;
        this.deletionPolicy = deletionPolicy;
    }

    @Transactional(readOnly = true)
    public Page<AdminOreumItem> list(OreumStatus status, Pageable pageable) {
        Page<Oreum> page = (status == null)
                ? oreums.findAll(pageable)
                : oreums.findAll((root, query, cb) -> cb.equal(root.get("status"), status), pageable);

        return page.map(oreum -> {
            long verificationCount = verifications.countByOreumId(oreum.getId());
            return new AdminOreumItem(
                    oreum.getId(),
                    oreum.getSlug(),
                    oreum.getName(),
                    oreum.getRegion(),
                    oreum.getDifficulty(),
                    oreum.getTheme(),
                    oreum.getAltitudeMeters(),
                    oreum.getFeaturedRank(),
                    oreum.getStatus(),
                    verificationCount
            );
        });
    }

    @Transactional(readOnly = true)
    public AdminOreumDetail detail(UUID oreumId) {
        Oreum oreum = findOreum(oreumId);
        VerificationPoint activePoint = verificationPoints.findByOreumIdAndActiveTrue(oreumId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "활성 인증지점이 없습니다."));
        long verificationCount = verifications.countByOreumId(oreumId);

        return new AdminOreumDetail(
                oreum.getId(),
                oreum.getSlug(),
                oreum.getName(),
                oreum.getRegion(),
                oreum.getDifficulty(),
                oreum.getTheme(),
                oreum.getSummary(),
                oreum.getAltitudeMeters(),
                oreum.getFeaturedRank(),
                oreum.isSynthetic(),
                oreum.getStatus(),
                verificationCount,
                AdminVerificationPointView.from(activePoint)
        );
    }

    @Transactional
    public AdminOreumDetail create(CreateOreumCommand cmd) {
        UUID oreumId = UUID.randomUUID();
        Oreum oreum = Oreum.create(
                oreumId,
                cmd.slug(),
                cmd.name(),
                cmd.region(),
                cmd.difficulty(),
                cmd.theme(),
                cmd.summary(),
                cmd.altitudeMeters(),
                cmd.featuredRank(),
                true
        );
        oreums.save(oreum);

        VerificationPoint point = VerificationPoint.create(
                UUID.randomUUID(),
                oreum,
                cmd.pointLabel(),
                cmd.latitude(),
                cmd.longitude(),
                cmd.radiusMeters(),
                1
        );
        verificationPoints.save(point);

        return new AdminOreumDetail(
                oreum.getId(),
                oreum.getSlug(),
                oreum.getName(),
                oreum.getRegion(),
                oreum.getDifficulty(),
                oreum.getTheme(),
                oreum.getSummary(),
                oreum.getAltitudeMeters(),
                cmd.featuredRank(),
                true,
                oreum.getStatus(),
                0L,
                AdminVerificationPointView.from(point)
        );
    }

    @Transactional
    public AdminOreumDetail updateMetadata(UUID oreumId, UpdateOreumCommand cmd) {
        Oreum oreum = findOreum(oreumId);
        oreum.updateMetadata(
                cmd.name(),
                cmd.region(),
                cmd.difficulty(),
                cmd.theme(),
                cmd.summary(),
                cmd.altitudeMeters(),
                cmd.featuredRank()
        );
        oreums.save(oreum);

        VerificationPoint activePoint = verificationPoints.findByOreumIdAndActiveTrue(oreumId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "활성 인증지점이 없습니다."));
        long verificationCount = verifications.countByOreumId(oreumId);

        return new AdminOreumDetail(
                oreum.getId(),
                oreum.getSlug(),
                oreum.getName(),
                oreum.getRegion(),
                oreum.getDifficulty(),
                oreum.getTheme(),
                oreum.getSummary(),
                oreum.getAltitudeMeters(),
                oreum.getFeaturedRank(),
                oreum.isSynthetic(),
                oreum.getStatus(),
                verificationCount,
                AdminVerificationPointView.from(activePoint)
        );
    }

    @Transactional
    public AdminVerificationPointView updateVerificationPoint(UUID oreumId, UpdateVerificationPointCommand cmd) {
        Oreum oreum = findOreum(oreumId);
        VerificationPoint oldPoint = verificationPoints.findByOreumIdAndActiveTrue(oreumId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "활성 인증지점이 없습니다."));

        oldPoint.deactivate();
        verificationPoints.save(oldPoint);

        int nextPolicyVersion = oldPoint.getPolicyVersion() + 1;
        VerificationPoint newPoint = VerificationPoint.create(
                UUID.randomUUID(),
                oreum,
                cmd.label(),
                cmd.latitude(),
                cmd.longitude(),
                cmd.radiusMeters(),
                nextPolicyVersion
        );
        verificationPoints.save(newPoint);

        return AdminVerificationPointView.from(newPoint);
    }

    @Transactional
    public void changeStatus(UUID oreumId, OreumStatus status) {
        Oreum oreum = findOreum(oreumId);
        oreum.changeStatus(status);
        oreums.save(oreum);
    }

    @Transactional
    public void delete(UUID oreumId) {
        long verificationCount = verifications.countByOreumId(oreumId);
        long challengeCount = locationChallenges.countByOreumId(oreumId);

        deletionPolicy.validateCanDelete(oreumId, verificationCount, challengeCount);

        Oreum oreum = findOreum(oreumId);
        List<VerificationPoint> points = verificationPoints.findByOreumId(oreumId);
        verificationPoints.deleteAll(points);
        oreums.delete(oreum);
    }

    private Oreum findOreum(UUID oreumId) {
        return oreums.findById(oreumId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "오름을 찾을 수 없습니다."));
    }

    public record CreateOreumCommand(
            String slug, String name, String region, String difficulty,
            String theme, String summary, int altitudeMeters, Integer featuredRank,
            String pointLabel, double latitude, double longitude, int radiusMeters
    ) {}

    public record UpdateOreumCommand(
            String name, String region, String difficulty,
            String theme, String summary, int altitudeMeters, Integer featuredRank
    ) {}

    public record UpdateVerificationPointCommand(
            String label, double latitude, double longitude, int radiusMeters
    ) {}

    public record AdminOreumItem(
            UUID id, String slug, String name, String region, String difficulty,
            String theme, int altitudeMeters, Integer featuredRank, OreumStatus status,
            long verificationCount
    ) {}

    public record AdminOreumDetail(
            UUID id, String slug, String name, String region, String difficulty,
            String theme, String summary, int altitudeMeters, Integer featuredRank,
            boolean synthetic, OreumStatus status, long verificationCount,
            AdminVerificationPointView verificationPoint
    ) {}

    public record AdminVerificationPointView(
            UUID pointId, String label, double latitude, double longitude,
            int radiusMeters, int policyVersion
    ) {
        public static AdminVerificationPointView from(VerificationPoint point) {
            return new AdminVerificationPointView(
                    point.getId(),
                    point.getLabel(),
                    point.latitude(),
                    point.longitude(),
                    point.getRadiusMeters(),
                    point.getPolicyVersion()
            );
        }
    }
}
