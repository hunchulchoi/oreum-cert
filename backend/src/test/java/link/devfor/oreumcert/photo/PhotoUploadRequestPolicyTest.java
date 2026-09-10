package link.devfor.oreumcert.photo;

import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.Test;

class PhotoUploadRequestPolicyTest {
    @Test
    void requiresExactlyOneCoverAmongOneToTenPhotos() {
        var policy = new PhotoUploadPolicy();
        assertThat(policy.validate(1, 0, "image/jpeg", 1, 1)).anyMatch(v -> v.contains("대표 사진"));
        assertThat(policy.validate(10, 1, "image/webp", 1, 1)).isEmpty();
    }
}
