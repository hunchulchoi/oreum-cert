package link.devfor.oreumcert.photo;

import static org.assertj.core.api.Assertions.assertThat;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PrivatePhotoObjectKeyTest {
    @Test
    void createsPrivateNonIdentifyingObjectKey() {
        var verificationId = UUID.fromString("c70a87a6-5705-4ece-a098-71700a52be47");
        String key = PrivatePhotoObjectKey.create("starter@example.test", verificationId, 2, "photo.webp");

        assertThat(key).isEqualTo("private/verifications/c70a87a6-5705-4ece-a098-71700a52be47/02.webp");
        assertThat(key).doesNotContain("starter").doesNotContain("photo");
    }
}
