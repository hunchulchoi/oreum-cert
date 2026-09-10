package link.devfor.oreumcert.photo;

import static org.assertj.core.api.Assertions.assertThat;
import java.time.Duration;
import org.junit.jupiter.api.Test;

class PhotoAccessLinkPolicyTest {
    @Test
    void capsPrivatePhotoLinksAtTwoMinutes() {
        assertThat(PhotoAccessLinkPolicy.expiry(Duration.ofMinutes(10))).isEqualTo(Duration.ofSeconds(120));
        assertThat(PhotoAccessLinkPolicy.expiry(Duration.ofSeconds(45))).isEqualTo(Duration.ofSeconds(45));
    }
}
