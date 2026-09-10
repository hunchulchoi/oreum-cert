package link.devfor.oreumcert.verification;

import java.util.UUID;
import link.devfor.oreumcert.location.LocationChallengeRepository;
import link.devfor.oreumcert.location.LocationVerdict;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
public class VerificationLocationLinkPolicy {
    private final LocationChallengeRepository challenges;

    public VerificationLocationLinkPolicy(LocationChallengeRepository challenges) {
        this.challenges = challenges;
    }

    public UUID requireAttachable(String userRef, UUID oreumId, UUID challengeId) {
        if (challengeId == null) return null;
        var challenge = challenges.findById(challengeId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "위치 판정 기록을 찾을 수 없습니다."));
        if (!challenge.getUserRef().equals(userRef) || !challenge.getOreumId().equals(oreumId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "다른 회원 또는 다른 오름의 위치 판정을 사용할 수 없습니다.");
        }
        if (challenge.getConsumedAt() == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "완료되지 않은 위치 판정은 인증에 연결할 수 없습니다.");
        }
        if (challenge.getVerdict() == LocationVerdict.OUT_OF_RANGE) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "인증 범위를 벗어난 위치 판정은 제출할 수 없습니다.");
        }
        return challenge.getId();
    }
}
