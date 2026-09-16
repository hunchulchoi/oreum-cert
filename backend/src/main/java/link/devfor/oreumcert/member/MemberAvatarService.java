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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;

@Service
public class MemberAvatarService {
    private static final Duration LINK_EXPIRY = Duration.ofSeconds(120);
    private static final Logger log = LoggerFactory.getLogger(MemberAvatarService.class);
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
            member.updateAvatar(key, sanitized.contentType(), now);
            scheduleReplacementCleanup(previous, key);
        } catch (RuntimeException failure) {
            deleteQuietly(key);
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
        member.clearAvatar(now);
        if (previous != null) scheduleRemovalCleanup(previous);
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

    private void scheduleReplacementCleanup(String previous, String created) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            if (previous != null) storage.delete(previous);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                if (previous != null) deleteQuietly(previous);
            }

            @Override
            public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED) deleteQuietly(created);
            }
        });
    }

    private void scheduleRemovalCleanup(String objectKey) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            storage.delete(objectKey);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                deleteQuietly(objectKey);
            }
        });
    }

    private void deleteQuietly(String objectKey) {
        try {
            storage.delete(objectKey);
        } catch (RuntimeException failure) {
            log.warn("avatar object cleanup failed for {}", objectKey, failure);
        }
    }

    private static String safeSegment(String userRef) {
        var sanitized = userRef.replaceAll("[^a-zA-Z0-9_-]", "-");
        return sanitized.isBlank() ? "member" : sanitized;
    }
}
