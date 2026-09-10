package link.devfor.oreumcert.progress;

import java.util.List;

public final class BadgePolicy {
    private static final List<Integer> THRESHOLDS = List.of(1, 10, 30, 100);
    public List<Integer> earnedFor(int approvedOreums) {
        return THRESHOLDS.stream().filter(threshold -> approvedOreums >= threshold).toList();
    }
}
