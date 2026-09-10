package link.devfor.oreumcert.photo;

import static org.assertj.core.api.Assertions.assertThat;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

class ImageDimensionsTest {
    @Test
    void readsPixelsFromDecodedImage() throws Exception {
        var bytes = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(200, 100, BufferedImage.TYPE_INT_RGB), "png", bytes);
        assertThat(ImageDimensions.pixels(new ByteArrayInputStream(bytes.toByteArray()))).isEqualTo(20_000L);
    }
}
