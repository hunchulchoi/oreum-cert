package link.devfor.oreumcert.location;

public record LocationDecision(
        LocationVerdict verdict,
        String reasonCode,
        int distanceBucketMeters,
        int accuracyBucketMeters,
        long measuredAgeSeconds
) {}
