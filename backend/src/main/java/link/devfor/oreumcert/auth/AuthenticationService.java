package link.devfor.oreumcert.auth;

import java.time.Instant;
import java.util.UUID;
import link.devfor.oreumcert.member.Member;
import link.devfor.oreumcert.member.MemberRepository;
import link.devfor.oreumcert.member.MemberRole;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AuthenticationService {
    public static final String SESSION_USER_REF = "oreum.auth.user-ref";
    public static final String SESSION_ROLE = "oreum.auth.role";
    private final MemberRepository members;
    private final ExternalIdentityRepository identities;

    public AuthenticationService(MemberRepository members, ExternalIdentityRepository identities) {
        this.members = members;
        this.identities = identities;
    }

    @Transactional
    public Principal mockLogin(AuthProvider provider, String providerSubject, Instant now) {
        if (provider != AuthProvider.DEMO) {
            throw new ResponseStatusException(HttpStatus.NOT_IMPLEMENTED,
                    "카카오·네이버 실연동은 개발자 앱과 콜백 등록 후 활성화됩니다. 현재는 DEMO 로그인만 가능합니다.");
        }
        if (providerSubject == null || providerSubject.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "DEMO 공급자 subject가 필요합니다.");
        }
        var existing = identities.findByProviderAndProviderSubject(provider, providerSubject.trim());
        if (existing.isPresent()) {
            var member = members.findByUserRef(existing.get().getUserRef())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "공급자 계정 매핑이 유효하지 않습니다."));
            requireUsable(member);
            return Principal.from(member);
        }
        String subject = providerSubject.trim();
        Member member = switch (subject) {
            case "starter" -> members.findByUserRef("starter").orElseGet(() -> members.save(Member.active("starter", now)));
            case "admin" -> members.findByUserRef("admin").orElseGet(() -> members.save(Member.administrator("admin", now)));
            default -> members.save(Member.active("demo-" + UUID.randomUUID(), now));
        };
        identities.save(ExternalIdentity.link(provider, providerSubject.trim(), member.getUserRef(), now));
        return Principal.from(member);
    }

    @Transactional(readOnly = true)
    public Principal profile(String userRef) {
        var member = members.findByUserRef(userRef).orElseThrow(AuthenticationService::unauthenticated);
        requireUsable(member);
        return Principal.from(member);
    }

    @Transactional
    public Principal kakaoLogin(String providerSubject, String displayName, Instant now) {
        if (providerSubject == null || providerSubject.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "카카오 계정 식별자를 확인하지 못했습니다.");
        }
        var subject = providerSubject.trim();
        var existing = identities.findByProviderAndProviderSubject(AuthProvider.KAKAO, subject);
        if (existing.isPresent()) {
            var member = members.findByUserRef(existing.get().getUserRef())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "카카오 계정 매핑이 유효하지 않습니다."));
            requireUsable(member);
            if (member.getDisplayName() == null || member.getDisplayName().isBlank()) {
                applyKakaoDisplayName(member, displayName, now);
            }
            return Principal.from(member);
        }
        var member = members.save(Member.active(kakaoUserRef(subject), now));
        applyKakaoDisplayName(member, displayName, now);
        identities.save(ExternalIdentity.link(AuthProvider.KAKAO, subject, member.getUserRef(), now));
        return Principal.from(member);
    }

    @Transactional
    public Principal updateProfile(String userRef, String displayName, Instant now) {
        var member = members.findByUserRef(userRef).orElseThrow(AuthenticationService::unauthenticated);
        requireUsable(member);
        var name = displayName == null ? "" : displayName.trim();
        if (name.isBlank()) throw new IllegalArgumentException("닉네임을 입력해 주세요.");
        member.updateDisplayName(name, now);
        return Principal.from(member);
    }

    @Transactional
    public void withdraw(String userRef, Instant now) {
        var member = members.findByUserRef(userRef).orElseThrow(AuthenticationService::unauthenticated);
        requireUsable(member);
        member.withdraw(now);
    }

    public static ResponseStatusException unauthenticated() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "로그인이 필요합니다.");
    }

    private static void requireUsable(Member member) {
        if (member.isWithdrawn()) throw unauthenticated();
    }

    private static void applyKakaoDisplayName(Member member, String displayName, Instant now) {
        if (displayName == null || displayName.isBlank()) return;
        var name = displayName.trim();
        member.updateDisplayName(name.length() > 100 ? name.substring(0, 100) : name, now);
    }

    private static String kakaoUserRef(String subject) {
        var prefix = "kakao-";
        if (prefix.length() + subject.length() <= 100) return prefix + subject;
        return prefix + UUID.nameUUIDFromBytes(subject.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    public record Principal(String userRef, MemberRole role, String displayName, boolean hasAvatar) {
        static Principal from(Member member) {
            return new Principal(member.getUserRef(), member.getRole(), member.getDisplayName(), member.hasAvatar());
        }
    }
}
