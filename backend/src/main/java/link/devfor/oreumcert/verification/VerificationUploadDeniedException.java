package link.devfor.oreumcert.verification;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.FORBIDDEN)
public class VerificationUploadDeniedException extends RuntimeException {
    public VerificationUploadDeniedException() { super("이 인증에 사진을 추가할 권한이 없습니다."); }
}
