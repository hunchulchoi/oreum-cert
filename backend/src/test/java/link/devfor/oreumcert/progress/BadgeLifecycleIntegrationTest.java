package link.devfor.oreumcert.progress;

import java.time.Instant;
import java.util.UUID;
import link.devfor.oreumcert.verification.VerificationRecord;
import link.devfor.oreumcert.verification.VerificationRecordRepository;
import link.devfor.oreumcert.verification.VerificationStatus;
import link.devfor.oreumcert.verification.VerificationWorkflowService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class BadgeLifecycleIntegrationTest {
    private static final String USER_REF = "badge-lifecycle-user";

    @Autowired private VerificationRecordRepository verifications;
    @Autowired private VerificationWorkflowService workflow;
    @Autowired private JdbcTemplate jdbc;

    @BeforeEach
    void setUp() {
        jdbc.execute("create table if not exists badge_reconciliation_locks (user_ref varchar(100) primary key)");
        jdbc.execute("create table if not exists user_badges (user_ref varchar(100) not null, threshold integer not null, granted_at timestamp with time zone not null, primary key (user_ref, threshold))");
        jdbc.update("delete from user_badges where user_ref = ?", USER_REF);
        jdbc.update("delete from badge_reconciliation_locks where user_ref = ?", USER_REF);
        verifications.deleteAll();
    }

    @Test
    @DisplayName("30번째 승인으로 배지를 지급하고 반려 후 회수, 재승인 후 복원한다")
    void grantsRevokesAndRestoresThirtiethMilestone() {
        var now = Instant.parse("2026-09-10T00:00:00Z");
        for (int index = 0; index < 29; index++) {
            verifications.save(approved(USER_REF, now));
        }
        var thirtieth = reviewPending(USER_REF, now);
        verifications.save(thirtieth);

        workflow.transition(thirtieth.getId(), VerificationStatus.APPROVED, "admin", "30번째 오름 승인", now.plusSeconds(1));
        assertThat(badgeThresholds()).containsExactly(1, 10, 30);

        workflow.transition(thirtieth.getId(), VerificationStatus.REVIEW_PENDING, "admin", "재심사 요청", now.plusSeconds(2));
        workflow.transition(thirtieth.getId(), VerificationStatus.REJECTED, "admin", "사진 증빙 반려", now.plusSeconds(3));
        assertThat(badgeThresholds()).containsExactly(1, 10);

        workflow.transition(thirtieth.getId(), VerificationStatus.REVIEW_PENDING, "admin", "보완 사진 재심사", now.plusSeconds(4));
        workflow.transition(thirtieth.getId(), VerificationStatus.APPROVED, "admin", "보완 증빙 승인", now.plusSeconds(5));
        assertThat(badgeThresholds()).containsExactly(1, 10, 30);
        assertThat(jdbc.queryForObject("select count(*) from user_badges where user_ref = ? and threshold = 30", Integer.class, USER_REF)).isEqualTo(1);
    }

    private static VerificationRecord reviewPending(String userRef, Instant now) {
        var record = VerificationRecord.create(userRef, UUID.randomUUID(), now);
        record.transitionTo(VerificationStatus.PROCESSING, null, now);
        record.transitionTo(VerificationStatus.REVIEW_PENDING, null, now);
        return record;
    }

    private static VerificationRecord approved(String userRef, Instant now) {
        var record = reviewPending(userRef, now);
        record.transitionTo(VerificationStatus.APPROVED, "seed 승인", now);
        return record;
    }

    private java.util.List<Integer> badgeThresholds() {
        return jdbc.queryForList("select threshold from user_badges where user_ref = ? order by threshold", Integer.class, USER_REF);
    }
}
