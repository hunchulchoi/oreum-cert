package link.devfor.oreumcert.photo;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public final class PhotoUploadPolicy {
    private static final Set<String> ALLOWED_TYPES = Set.of("image/jpeg", "image/png", "image/webp");
    private static final long MAX_BYTES = 10L * 1024 * 1024;
    private static final long MAX_PIXELS = 20_000_000L;

    public List<String> validate(int fileCount, int coverCount, String contentType, long sizeBytes, long pixels) {
        var violations = new ArrayList<String>();
        if (fileCount < 1 || fileCount > 10) violations.add("사진은 최대 10장까지 업로드할 수 있습니다.");
        if (coverCount != 1) violations.add("대표 사진은 정확히 1장이어야 합니다.");
        if (!ALLOWED_TYPES.contains(contentType)) violations.add("JPEG, PNG, WebP 이미지만 업로드할 수 있습니다.");
        if (sizeBytes < 1 || sizeBytes > MAX_BYTES) violations.add("사진 한 장은 10MB 이하여야 합니다.");
        if (pixels < 1 || pixels > MAX_PIXELS) violations.add("사진 한 장은 20MP 이하여야 합니다.");
        return List.copyOf(violations);
    }
}
