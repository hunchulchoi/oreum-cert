package link.devfor.oreumcert.progress;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class ProgressPolicyTest {
    @Test
    void countsEachApprovedOreumOnlyOnce() {
        var first = UUID.randomUUID();
        var second = UUID.randomUUID();

        var progress = new ProgressPolicy().fromApprovedOreums(java.util.List.of(first, first, second));

        assertThat(progress.approvedOreums()).isEqualTo(2);
        assertThat(progress.totalOreums()).isEqualTo(100);
    }
}
