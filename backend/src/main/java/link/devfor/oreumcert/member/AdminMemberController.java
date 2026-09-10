package link.devfor.oreumcert.member;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/admin/members")
@Validated
public class AdminMemberController {
    private final AdminMemberService memberService;

    public AdminMemberController(AdminMemberService memberService) {
        this.memberService = memberService;
    }

    @GetMapping
    public MemberPage list(
            @RequestHeader(value = "X-Demo-Role", defaultValue = "member") String role,
            @RequestParam(required = false) MemberStatus status,
            @RequestParam(defaultValue = "0") @jakarta.validation.constraints.Min(0) int page,
            @RequestParam(defaultValue = "20") @jakarta.validation.constraints.Min(1) @jakarta.validation.constraints.Max(50) int size
    ) {
        requireAdmin(role);
        var pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.ASC, "userRef"));
        var result = memberService.list(status, pageable);
        return new MemberPage(
                result.getContent(),
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages()
        );
    }

    @GetMapping("/{userRef}")
    public AdminMemberService.AdminMemberItem detail(
            @RequestHeader(value = "X-Demo-Role", defaultValue = "member") String role,
            @PathVariable String userRef
    ) {
        requireAdmin(role);
        return memberService.detail(userRef);
    }

    @PatchMapping("/{userRef}/status")
    public AdminMemberService.AdminMemberItem updateStatus(
            @RequestHeader(value = "X-Demo-Role", defaultValue = "member") String role,
            @PathVariable String userRef,
            @Valid @RequestBody StatusUpdateRequest request
    ) {
        requireAdmin(role);
        return memberService.updateStatus(userRef, request.status(), request.reason(), Instant.now());
    }

    private static void requireAdmin(String role) {
        if (!"admin".equals(role)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "관리자만 회원 상태를 관리할 수 있습니다.");
        }
    }

    public record StatusUpdateRequest(
            @NotNull MemberStatus status,
            String reason
    ) {}

    public record MemberPage(
            List<AdminMemberService.AdminMemberItem> items,
            int page,
            int size,
            long totalElements,
            int totalPages
    ) {}
}
