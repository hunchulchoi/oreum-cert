package link.devfor.oreumcert.photo;

import static org.assertj.core.api.Assertions.assertThat;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PhotoRecordTest {
    @Test
    void retainsOnlyPrivateMetadataForSevenDays() {
        Instant uploadedAt = Instant.parse("2026-09-10T00:00:00Z");
        var photo = PhotoRecord.create("starter", UUID.randomUUID(), "private/verifications/a/01.jpg", "image/jpeg", 512L, uploadedAt);

        assertThat(photo.getExpiresAt()).isEqualTo(Instant.parse("2026-09-17T00:00:00Z"));
        assertThat(photo.getObjectKey()).doesNotContain("starter");
        assertThat(photo.getContentType()).isEqualTo("image/jpeg");
    }
}
