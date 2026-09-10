package link.devfor.oreumcert.photo;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.CONFLICT)
public class PhotoUploadConflictException extends RuntimeException {
    public PhotoUploadConflictException() {
        super("이 인증에는 다른 사진 batch가 이미 제출되었습니다.");
    }
}
