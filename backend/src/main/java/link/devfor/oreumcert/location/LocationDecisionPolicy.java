package link.devfor.oreumcert.location;

import java.time.Duration;
import java.time.Instant;
import org.springframework.stereotype.Component;

@Component
public class LocationDecisionPolicy {
    private static final double EARTH_RADIUS_METERS = 6_371_008.8;

    public LocationDecision decide(
            double pointLatitude,
            double pointLongitude,
            int radiusMeters,
            int maxAccuracyMeters,
            int maxAgeSeconds,
            double measuredLatitude,
            double measuredLongitude,
            double accuracyMeters,
            Instant measuredAt,
            Instant now
    ) {
        validateCoordinate(measuredLatitude, measuredLongitude);
        if (!Double.isFinite(accuracyMeters) || accuracyMeters < 0) {
            throw new IllegalArgumentException("accuracyMeters must be a finite, non-negative number");
        }

        long ageSeconds = Duration.between(measuredAt, now).getSeconds();
        double distanceMeters = haversine(pointLatitude, pointLongitude, measuredLatitude, measuredLongitude);
        int distanceBucket = bucket(distanceMeters);
        int accuracyBucket = bucket(accuracyMeters);

        if (ageSeconds < -5 || ageSeconds > maxAgeSeconds) {
            return new LocationDecision(LocationVerdict.REVIEW_REQUIRED, "STALE_MEASUREMENT",
                    distanceBucket, accuracyBucket, ageSeconds);
        }
        if (accuracyMeters > maxAccuracyMeters) {
            return new LocationDecision(LocationVerdict.REVIEW_REQUIRED, "LOW_ACCURACY",
                    distanceBucket, accuracyBucket, ageSeconds);
        }
        if (distanceMeters + accuracyMeters <= radiusMeters) {
            return new LocationDecision(LocationVerdict.QUALIFIED, "WITHIN_POLICY",
                    distanceBucket, accuracyBucket, ageSeconds);
        }
        if (distanceMeters <= radiusMeters) {
            return new LocationDecision(LocationVerdict.REVIEW_REQUIRED, "BOUNDARY_UNCERTAIN",
                    distanceBucket, accuracyBucket, ageSeconds);
        }
        return new LocationDecision(LocationVerdict.OUT_OF_RANGE, "OUT_OF_RANGE",
                distanceBucket, accuracyBucket, ageSeconds);
    }

    static double haversine(double lat1, double lon1, double lat2, double lon2) {
        double latDistance = Math.toRadians(lat2 - lat1);
        double lonDistance = Math.toRadians(lon2 - lon1);
        double a = Math.sin(latDistance / 2) * Math.sin(latDistance / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(lonDistance / 2) * Math.sin(lonDistance / 2);
        return EARTH_RADIUS_METERS * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }

    private static void validateCoordinate(double latitude, double longitude) {
        if (!Double.isFinite(latitude) || latitude < -90 || latitude > 90
                || !Double.isFinite(longitude) || longitude < -180 || longitude > 180) {
            throw new IllegalArgumentException("invalid latitude or longitude");
        }
    }

    private static int bucket(double meters) {
        return (int) (Math.round(meters / 10.0) * 10);
    }
}
