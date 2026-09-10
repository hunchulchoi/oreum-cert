package link.devfor.oreumcert.progress;

import java.util.Collection;
import java.util.UUID;

public final class ProgressPolicy {
    private static final int TOTAL_OREUMS = 100;
    public Progress fromApprovedOreums(Collection<UUID> approvedOreumIds) {
        return new Progress((int) approvedOreumIds.stream().distinct().count(), TOTAL_OREUMS);
    }
    public record Progress(int approvedOreums, int totalOreums) {}
}
