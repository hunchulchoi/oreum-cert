package link.devfor.oreumcert.photo;

import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;
import javax.imageio.ImageIO;
import javax.imageio.stream.ImageInputStream;

/** Detects image type from bytes; request headers and file names are not trusted. */
public final class ImageContentTypeDetector {
    public String detect(InputStream source) {
        try (ImageInputStream input = ImageIO.createImageInputStream(source)) {
            if (input == null) throw new IllegalArgumentException("실제 파일 형식을 확인할 수 없습니다.");
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) throw new IllegalArgumentException("실제 파일 형식을 확인할 수 없습니다.");
            var reader = readers.next();
            try {
                return switch (reader.getFormatName().toLowerCase(Locale.ROOT)) {
                    case "jpeg", "jpg" -> "image/jpeg";
                    case "png" -> "image/png";
                    case "webp" -> "image/webp";
                    default -> throw new IllegalArgumentException("지원하지 않는 실제 파일 형식입니다.");
                };
            } finally {
                reader.dispose();
            }
        } catch (IOException exception) {
            throw new IllegalArgumentException("실제 파일 형식을 확인할 수 없습니다.", exception);
        }
    }

    public void requireMatches(String declaredContentType, InputStream source) {
        String actualContentType = detect(source);
        if (!actualContentType.equals(declaredContentType)) {
            throw new IllegalArgumentException("요청 형식과 실제 파일 형식이 일치하지 않습니다.");
        }
    }
}
