package link.devfor.oreumcert.config;

import jakarta.annotation.PostConstruct;
import javax.imageio.ImageIO;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ImageIoConfiguration {
    @PostConstruct
    void registerServletImageReaders() {
        ImageIO.scanForPlugins();
    }
}
