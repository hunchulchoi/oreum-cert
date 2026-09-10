package link.devfor.oreumcert.photo;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.FORBIDDEN)
public class PhotoAccessDeniedException extends RuntimeException {
    public PhotoAccessDeniedException() {
        super("이 사진에 접근할 권한이 없습니다.");
    }
}
