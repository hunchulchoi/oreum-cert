package link.devfor.oreumcert.photo;

import static org.assertj.core.api.Assertions.assertThat;
import io.minio.MinioClient;
import link.devfor.oreumcert.config.MinioStorageConfiguration;
import link.devfor.oreumcert.config.OreumProperties;
import org.junit.jupiter.api.Test;

class MinioStorageConfigurationTest {
    @Test
    void createsClientFromConfiguredPrivateStorage() {
        var properties = new OreumProperties(true, new OreumProperties.Location(50, 60, 120),
                new OreumProperties.Storage("http://minio:9000", "http://minio:9000", "oreum", "key", "secret", "us-east-1"));
        assertThat(new MinioStorageConfiguration().minioClient(properties)).isInstanceOf(MinioClient.class);
    }
}
