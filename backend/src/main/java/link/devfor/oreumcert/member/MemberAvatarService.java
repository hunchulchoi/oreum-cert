package link.devfor.oreumcert.member;

import java.io.ByteArrayInputStream;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import link.devfor.oreumcert.photo.ImageContentTypeDetector;
import link.devfor.oreumcert.photo.ImageDimensions;
import link.devfor.oreumcert.photo.ImageSanitizer;
import link.devfor.oreumcert.photo.MinioPrivatePhotoStorage;
import link.devfor.oreumcert.photo.PhotoUploadPolicy;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class MemberAvatarService {
    private static final Duration LINK_EXPIRY = Duration.ofSeconds(120);
    private final MemberRepository members;
    private final MinioPrivatePhotoStorage storage;

    public MemberAvatarService(MemberRepository members, MinioPrivatePhotoStorage storage) {
        this.members = members;
        this.storage = storage;
    }

    @Transactional
    public Member upload(String userRef, String declaredContentType, byte[] original, Instant now) {
        var member = requireUsable(userRef);
        new ImageContentTypeDetector().requireMatches(declaredContentType, new ByteArrayInputStream(original));
        long pixels = ImageDimensions.pixels(new ByteArrayInputStream(original));
        var violations = new PhotoUploadPolicy().validate(1, 1, declaredContentType, original.length, pixels);
        if (!violations.isEmpty()) throw new IllegalArgumentException(String.join(" ", violations));
        var sanitized = new ImageSanitizer().sanitize(new ByteArrayInputStream(original), declaredContentType);
        var key = "private/avatars/%s/%s.%s".formatted(safeSegment(userRef), UUID.randomUUID(),
                ImageSanitizer.extensionFor(sanitized.contentType()));
        var previous = member.getAvatarObjectKey();
        storage.put(key, sanitized.contentType(), sanitized.bytes().length, new ByteArrayInputStream(sanitized.bytes()));
        try {
            deleteStale(previous, key);
            member.updateAvatar(key, sanitized.contentType(), now);
        } catch (RuntimeException failure) {
            try {
                storage.delete(key);
            } catch (RuntimeException ignored) { }
            throw failure;
        }
        return member;
    }

    @Transactional(readOnly = true)
    public String accessLink(String userRef) {
        var member = requireUsable(userRef);
        var key = member.getAvatarObjectKey();
        if (key == null || key.isBlank()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "등록된 프로필 사진이 없습니다.");
        }
        return storage.readUrl(key, LINK_EXPIRY);
    }

    @Transactional
    public Member remove(String userRef, Instant now) {
        var member = requireUsable(userRef);
        var previous = member.getAvatarObjectKey();
        deleteStale(previous, null);
        member.clearAvatar(now);
        return member;
    }

    private Member requireUsable(String userRef) {
        var member = members.findByUserRef(userRef)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "로그인이 필요합니다."));
        if (member.isWithdrawn()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "로그인이 필요합니다.");
        }
        return member;
    }

    private void deleteStale(String previous, String keep) {
        if (previous == null || previous.equals(keep)) return;
        storage.delete(previous);
    }

    private static String safeSegment(String userRef) {
        var sanitized = userRef.replaceAll("[^a-zA-Z0-9_-]", "-");
        return sanitized.isBlank() ? "member" : sanitized;
    }
}
