package link.devfor.oreumcert.oreum;

import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
public class OreumDeletionPolicy {

    public void validateCanDelete(UUID oreumId, long verificationCount, long challengeCount) {
        if (verificationCount > 0) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    String.format("오름(%s)에 연결된 검증 기록이 존재하여 삭제할 수 없습니다. 대신 상태를 RETIRED 또는 HIDDEN으로 변경하십시오.", oreumId)
            );
        }
        if (challengeCount > 0) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    String.format("오름(%s)에 연결된 위치 판정 기록이 존재하여 삭제할 수 없습니다. 대신 상태를 RETIRED 또는 HIDDEN으로 변경하십시오.", oreumId)
            );
        }
    }
}
