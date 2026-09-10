package link.devfor.oreumcert.photo;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import javax.imageio.ImageIO;

public final class ImageDimensions {
    private ImageDimensions() {}

    public static long pixels(InputStream stream) {
        try {
            BufferedImage image = ImageIO.read(stream);
            if (image == null) throw new IllegalArgumentException("유효한 이미지 파일이 아닙니다.");
            return (long) image.getWidth() * image.getHeight();
        } catch (IOException exception) {
            throw new IllegalArgumentException("이미지 정보를 읽을 수 없습니다.", exception);
        }
    }
}
