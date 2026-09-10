package link.devfor.oreumcert.photo;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import javax.imageio.ImageIO;

/** Produces a metadata-free PNG thumbnail whose longest edge is at most 512 pixels. */
public final class ImageThumbnail {
    private static final int MAX_EDGE = 512;

    public byte[] create(InputStream source) {
        try {
            BufferedImage image = ImageIO.read(source);
            if (image == null) throw new IllegalArgumentException("유효한 이미지 파일이 아닙니다.");
            double scale = Math.min(1d, (double) MAX_EDGE / Math.max(image.getWidth(), image.getHeight()));
            int width = Math.max(1, (int) Math.round(image.getWidth() * scale));
            int height = Math.max(1, (int) Math.round(image.getHeight() * scale));
            int targetType = image.getColorModel().hasAlpha() ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB;
            var thumbnail = new BufferedImage(width, height, targetType);
            Graphics2D graphics = thumbnail.createGraphics();
            try {
                graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
                graphics.drawImage(image, 0, 0, width, height, null);
            } finally {
                graphics.dispose();
            }
            var output = new ByteArrayOutputStream();
            ImageIO.write(thumbnail, "png", output);
            return output.toByteArray();
        } catch (IOException exception) {
            throw new IllegalArgumentException("이미지 정보를 읽을 수 없습니다.", exception);
        }
    }
}
