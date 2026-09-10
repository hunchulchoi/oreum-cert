package link.devfor.oreumcert.photo;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

class ImageSanitizerTest {
    @Test
    void rewritesJpegWithoutExifPayload() throws Exception {
        var source = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB), "jpeg", source);
        byte[] original = source.toByteArray();
        byte[] exif = "Exif\u0000\u0000GPS-RAW-LOCATION".getBytes(StandardCharsets.US_ASCII);
        var tagged = new ByteArrayOutputStream();
        tagged.write(original, 0, 2);
        tagged.write(0xff);
        tagged.write(0xe1);
        tagged.write((exif.length + 2) >>> 8);
        tagged.write((exif.length + 2) & 0xff);
        tagged.write(exif);
        tagged.write(original, 2, original.length - 2);

        var sanitized = new ImageSanitizer().sanitize(new ByteArrayInputStream(tagged.toByteArray()), "image/jpeg");

        assertThat(sanitized.contentType()).isEqualTo("image/jpeg");
        assertThat(new String(sanitized.bytes(), StandardCharsets.ISO_8859_1)).doesNotContain("Exif");
        assertThat(ImageIO.read(new ByteArrayInputStream(sanitized.bytes()))).isNotNull();
    }
}
