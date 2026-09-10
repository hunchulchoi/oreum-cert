package link.devfor.oreumcert.location;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;
import link.devfor.oreumcert.config.OreumProperties;
import link.devfor.oreumcert.oreum.VerificationPointRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class LocationChallengeService {
    private final LocationChallengeRepository challenges;
    private final VerificationPointRepository verificationPoints;
    private final LocationDecisionPolicy policy;
    private final OreumProperties properties;
    private final SecureRandom secureRandom = new SecureRandom();
    private final Clock clock = Clock.systemUTC();

    public LocationChallengeService(LocationChallengeRepository challenges,
                                    VerificationPointRepository verificationPoints,
                                    LocationDecisionPolicy policy,
                                    OreumProperties properties) {
        this.challenges = challenges;
        this.verificationPoints = verificationPoints;
        this.policy = policy;
        this.properties = properties;
    }

    @Transactional
    public IssuedChallenge issue(String userRef, UUID oreumId) {
        requireDemoMode();
        var point = verificationPoints.findByOreumIdAndActiveTrue(oreumId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "활성 인증지점이 없습니다."));
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        String nonce = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        Instant expiresAt = clock.instant().plusSeconds(properties.location().nonceTtlSeconds());
        var challenge = challenges.save(LocationChallenge.issue(userRef, oreumId, point.getId(), sha256(nonce), expiresAt));
        return new IssuedChallenge(challenge.getId(), nonce, expiresAt, point.getRadiusMeters(),
                properties.location().maxAccuracyMeters(), properties.location().maxAgeSeconds(),
                point.getPolicyVersion());
    }

    @Transactional
    public LocationDecision evaluate(String userRef, String idempotencyKey, DecisionRequest request) {
        requireDemoMode();
        var challenge = challenges.findByNonceHashAndUserRefForUpdate(sha256(request.nonce()), userRef)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "위치 확인 요청을 찾을 수 없습니다."));
        if (challenge.getConsumedAt() != null) {
            if (idempotencyKey.equals(challenge.getIdempotencyKey())) {
                return storedDecision(challenge);
            }
            throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 사용한 위치 확인 요청입니다.");
        }
        Instant now = clock.instant();
        if (challenge.getExpiresAt().isBefore(now)) {
            throw new ResponseStatusException(HttpStatus.GONE, "위치 확인 요청이 만료되었습니다. 다시 측정해 주세요.");
        }
        var point = verificationPoints.findById(challenge.getVerificationPointId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "인증지점 설정이 변경되었습니다."));
        var decision = policy.decide(point.latitude(), point.longitude(), point.getRadiusMeters(),
                properties.location().maxAccuracyMeters(), properties.location().maxAgeSeconds(),
                request.latitude(), request.longitude(), request.accuracyMeters(), request.measuredAt(), now);
        challenge.consume(idempotencyKey, decision, now, point.getPolicyVersion());
        return decision;
    }

    private static LocationDecision storedDecision(LocationChallenge challenge) {
        return new LocationDecision(challenge.getVerdict(), challenge.getReasonCode(),
                challenge.getDistanceBucketMeters(), challenge.getAccuracyBucketMeters(),
                challenge.getMeasuredAgeSeconds());
    }

    private void requireDemoMode() {
        if (!properties.demoMode()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "데모 위치 확인은 운영 모드에서 사용할 수 없습니다.");
        }
    }

    private static String sha256(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    public record IssuedChallenge(UUID id, String nonce, Instant expiresAt, int radiusMeters,
                                  int maxAccuracyMeters, int maxAgeSeconds, int policyVersion) {}

    public record DecisionRequest(String nonce, double latitude, double longitude,
                                  double accuracyMeters, Instant measuredAt) {}
}
