package link.devfor.oreumcert.photo;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

class ImageThumbnailTest {
    @Test
    void createsPngWithLongestSideAtMost512Pixels() throws Exception {
        var source = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(2048, 1024, BufferedImage.TYPE_INT_RGB), "png", source);

        byte[] thumbnail = new ImageThumbnail().create(new ByteArrayInputStream(source.toByteArray()));

        var image = ImageIO.read(new ByteArrayInputStream(thumbnail));
        assertThat(image.getWidth()).isEqualTo(512);
        assertThat(image.getHeight()).isEqualTo(256);
    }
}
