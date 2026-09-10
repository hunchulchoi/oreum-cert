package link.devfor.oreumcert.progress;

import java.util.Set;
import java.util.TreeSet;

public final class BadgeReconciliationPolicy {
    public Change reconcile(Set<Integer> current, Set<Integer> desired) {
        var grant = new TreeSet<>(desired);
        grant.removeAll(current);
        var revoke = new TreeSet<>(current);
        revoke.removeAll(desired);
        return new Change(Set.copyOf(grant), Set.copyOf(revoke));
    }
    public record Change(Set<Integer> grant, Set<Integer> revoke) {}
}
