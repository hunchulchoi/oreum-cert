package link.devfor.oreumcert.photo;

import java.time.Duration;

public final class PhotoAccessLinkPolicy {
    private static final Duration MAX_EXPIRY = Duration.ofSeconds(120);

    private PhotoAccessLinkPolicy() {}

    public static Duration expiry(Duration requested) {
        if (requested == null || requested.isNegative() || requested.isZero()) {
            throw new IllegalArgumentException("접근 링크 만료 시간은 양수여야 합니다.");
        }
        return requested.compareTo(MAX_EXPIRY) > 0 ? MAX_EXPIRY : requested;
    }
}
