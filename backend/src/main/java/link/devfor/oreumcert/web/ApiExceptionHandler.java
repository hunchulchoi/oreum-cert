package link.devfor.oreumcert.web;

import java.net.URI;
import jakarta.validation.ConstraintViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class ApiExceptionHandler {
    @ExceptionHandler(IllegalArgumentException.class)
    ProblemDetail invalidArgument(IllegalArgumentException exception) {
        var detail = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, exception.getMessage());
        detail.setType(URI.create("https://oreum.devfor.link/problems/invalid-location"));
        detail.setTitle("위치 측정값을 확인해 주세요.");
        detail.setProperty("code", "INVALID_LOCATION");
        return detail;
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail invalidRequest(MethodArgumentNotValidException exception) {
        var detail = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "필수 요청값이 없거나 형식이 올바르지 않습니다.");
        detail.setType(URI.create("https://oreum.devfor.link/problems/invalid-request"));
        detail.setTitle("요청을 확인해 주세요.");
        detail.setProperty("code", "INVALID_REQUEST");
        return detail;
    }

    @ExceptionHandler(ConstraintViolationException.class)
    ProblemDetail invalidConstraint(ConstraintViolationException exception) {
        var detail = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "요청값의 범위를 확인해 주세요.");
        detail.setType(URI.create("https://oreum.devfor.link/problems/invalid-request"));
        detail.setTitle("요청을 확인해 주세요.");
        detail.setProperty("code", "INVALID_REQUEST");
        return detail;
    }

    @ExceptionHandler(link.devfor.oreumcert.member.MemberSuspendedException.class)
    ProblemDetail memberSuspended(link.devfor.oreumcert.member.MemberSuspendedException exception) {
        var detail = ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, exception.getMessage());
        detail.setType(URI.create("https://oreum.devfor.link/problems/member-suspended"));
        detail.setTitle("이용이 정지된 회원입니다.");
        detail.setProperty("code", "MEMBER_SUSPENDED");
        return detail;
    }
}
