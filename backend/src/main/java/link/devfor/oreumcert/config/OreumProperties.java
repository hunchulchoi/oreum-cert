package link.devfor.oreumcert.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "oreum")
public record OreumProperties(
        boolean demoMode,
        @Valid Location location,
        @Valid Storage storage
) {
    public record Location(
            @Min(1) @Max(500) int maxAccuracyMeters,
            @Min(1) @Max(600) int maxAgeSeconds,
            @Min(30) @Max(600) int nonceTtlSeconds
    ) {}

    public record Storage(
            @NotBlank String endpoint,
            @NotBlank String publicUrl,
            @NotBlank String bucket,
            @NotBlank String accessKey,
            @NotBlank String secretKey,
            @NotBlank String region
    ) {}
}
