package link.devfor.oreumcert.photo;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import javax.imageio.ImageIO;

/** Re-encodes accepted images so source metadata, including EXIF location, is never retained. */
public final class ImageSanitizer {
    public SanitizedImage sanitize(InputStream source, String sourceContentType) {
        String targetContentType = targetContentType(sourceContentType);
        try {
            BufferedImage image = ImageIO.read(source);
            if (image == null) throw new IllegalArgumentException("유효한 이미지 파일이 아닙니다.");
            var output = new ByteArrayOutputStream();
            if (!ImageIO.write(image, formatFor(targetContentType), output)) {
                throw new IllegalArgumentException("지원하지 않는 이미지 형식입니다.");
            }
            return new SanitizedImage(targetContentType, output.toByteArray());
        } catch (IOException exception) {
            throw new IllegalArgumentException("이미지 정보를 읽을 수 없습니다.", exception);
        }
    }

    public static String extensionFor(String contentType) {
        return switch (contentType) {
            case "image/jpeg" -> "jpg";
            case "image/png" -> "png";
            default -> throw new IllegalArgumentException("지원하지 않는 이미지 형식입니다.");
        };
    }

    private static String targetContentType(String sourceContentType) {
        return switch (sourceContentType) {
            case "image/jpeg", "image/png" -> sourceContentType;
            case "image/webp" -> "image/png";
            default -> throw new IllegalArgumentException("지원하지 않는 이미지 형식입니다.");
        };
    }

    private static String formatFor(String contentType) {
        return contentType.equals("image/jpeg") ? "jpeg" : "png";
    }

    public record SanitizedImage(String contentType, byte[] bytes) {}
}
