package link.devfor.oreumcert.photo;

import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.Test;

class PhotoUploadPolicyTest {
    private final PhotoUploadPolicy policy = new PhotoUploadPolicy();

    @Test
    void acceptsAConstrainedJpegCover() {
        assertThat(policy.validate(1, 1, "image/jpeg", 10 * 1024 * 1024L, 20_000_000L)).isEmpty();
    }

    @Test
    void rejectsUnsupportedFormatAndTooManyFiles() {
        var violations = policy.validate(11, 1, "image/gif", 100, 100);
        assertThat(violations).anyMatch(message -> message.contains("사진은 최대 10장"));
        assertThat(violations).anyMatch(message -> message.contains("JPEG, PNG, WebP"));
    }
}
