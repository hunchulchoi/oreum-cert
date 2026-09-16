package link.devfor.oreumcert.auth;

import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import link.devfor.oreumcert.member.MemberAvatarService;
import link.devfor.oreumcert.member.MemberRole;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1")
public class AuthenticationController {
    private final AuthenticationService authentication;
    private final MemberAvatarService avatars;

    public AuthenticationController(AuthenticationService authentication, MemberAvatarService avatars) {
        this.authentication = authentication;
        this.avatars = avatars;
    }

    @PostMapping("/auth/mock/login")
    public LoginResponse mockLogin(@Valid @RequestBody LoginRequest request, HttpSession session) {
        var principal = authentication.mockLogin(request.provider(), request.providerSubject(), Instant.now());
        session.setAttribute(AuthenticationService.SESSION_USER_REF, principal.userRef());
        session.setAttribute(AuthenticationService.SESSION_ROLE, principal.role().name());
        return new LoginResponse(principal.userRef(), principal.role(), true, principal.hasAvatar());
    }

    @PostMapping("/auth/logout")
    @org.springframework.web.bind.annotation.ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(HttpSession session) { session.invalidate(); }

    @GetMapping("/me/profile")
    public ProfileResponse profile(HttpSession session) { return ProfileResponse.from(authentication.profile(userRef(session))); }

    @PatchMapping("/me/profile")
    public ProfileResponse updateProfile(@Valid @RequestBody ProfileUpdateRequest request, HttpSession session) {
        return ProfileResponse.from(authentication.updateProfile(userRef(session), request.displayName(), Instant.now()));
    }

    @PostMapping(value = "/me/avatar", consumes = "multipart/form-data")
    public ProfileResponse uploadAvatar(@RequestPart("file") MultipartFile file, HttpSession session) throws java.io.IOException {
        var member = avatars.upload(userRef(session), file.getContentType(), file.getBytes(), Instant.now());
        return new ProfileResponse(member.getUserRef(), member.getRole(), member.getDisplayName(), member.hasAvatar());
    }

    @GetMapping("/me/avatar/access-link")
    public AvatarLinkResponse avatarAccessLink(HttpSession session) {
        return new AvatarLinkResponse(avatars.accessLink(userRef(session)));
    }

    @DeleteMapping("/me/avatar")
    @org.springframework.web.bind.annotation.ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeAvatar(HttpSession session) {
        avatars.remove(userRef(session), Instant.now());
    }

    @DeleteMapping("/me")
    @Transactional
    @org.springframework.web.bind.annotation.ResponseStatus(HttpStatus.NO_CONTENT)
    public void withdraw(HttpSession session) {
        var userRef = userRef(session);
        avatars.remove(userRef, Instant.now());
        authentication.withdraw(userRef, Instant.now());
        session.invalidate();
    }

    private static String userRef(HttpSession session) {
        var userRef = session.getAttribute(AuthenticationService.SESSION_USER_REF);
        if (!(userRef instanceof String value) || value.isBlank()) throw AuthenticationService.unauthenticated();
        return value;
    }

    public record LoginRequest(@NotNull AuthProvider provider, @NotBlank @Size(max = 255) String providerSubject) {}
    public record LoginResponse(String userRef, MemberRole role, boolean demo, boolean hasAvatar) {}
    public record ProfileUpdateRequest(@NotBlank @Size(max = 100) String displayName) {}
    public record AvatarLinkResponse(String url) {}
    public record ProfileResponse(String userRef, MemberRole role, String displayName, boolean hasAvatar) {
        static ProfileResponse from(AuthenticationService.Principal principal) {
            return new ProfileResponse(principal.userRef(), principal.role(), principal.displayName(), principal.hasAvatar());
        }
    }
}
