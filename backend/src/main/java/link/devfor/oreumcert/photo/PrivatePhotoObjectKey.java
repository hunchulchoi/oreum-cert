package link.devfor.oreumcert.photo;

import java.util.Locale;
import java.util.Set;
import java.util.UUID;

public final class PrivatePhotoObjectKey {
    private static final Set<String> EXTENSIONS = Set.of("jpg", "jpeg", "png", "webp");

    private PrivatePhotoObjectKey() {}

    public static String create(String ignoredUserRef, UUID verificationId, int sequence, String originalFilename) {
        if (verificationId == null || sequence < 1 || sequence > 10) {
            throw new IllegalArgumentException("유효한 인증 사진 순번이 아닙니다.");
        }
        String extension = extensionOf(originalFilename);
        return "private/verifications/%s/%02d.%s".formatted(verificationId, sequence, extension);
    }

    private static String extensionOf(String filename) {
        int separator = filename == null ? -1 : filename.lastIndexOf('.');
        String extension = separator < 0 ? "" : filename.substring(separator + 1).toLowerCase(Locale.ROOT);
        if (!EXTENSIONS.contains(extension)) throw new IllegalArgumentException("지원하지 않는 사진 확장자입니다.");
        return extension.equals("jpeg") ? "jpg" : extension;
    }
}
