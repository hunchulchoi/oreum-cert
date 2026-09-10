package link.devfor.oreumcert.config;

import io.minio.MinioClient;
import link.devfor.oreumcert.photo.MinioPrivatePhotoStorage;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class MinioStorageConfiguration {
    @Bean
    public MinioClient minioClient(OreumProperties properties) {
        var storage = properties.storage();
        return MinioClient.builder().endpoint(storage.endpoint())
                .credentials(storage.accessKey(), storage.secretKey()).region(storage.region()).build();
    }

    @Bean
    public MinioPrivatePhotoStorage privatePhotoStorage(MinioClient client, OreumProperties properties) {
        return new MinioPrivatePhotoStorage(client, properties.storage().bucket());
    }
}
