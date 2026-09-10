package link.devfor.oreumcert.progress;

import java.util.List;
import link.devfor.oreumcert.verification.VerificationRecordRepository;
import link.devfor.oreumcert.verification.VerificationStatus;
import org.springframework.stereotype.Service;

@Service
public class ProgressService {
    private final VerificationRecordRepository verifications;
    private final ProgressPolicy progressPolicy = new ProgressPolicy();
    private final BadgePolicy badgePolicy = new BadgePolicy();

    public ProgressService(VerificationRecordRepository verifications) {
        this.verifications = verifications;
    }

    public Snapshot snapshot(String userRef) {
        var approved = verifications.findDistinctOreumIdsByUserRefAndStatus(userRef, VerificationStatus.APPROVED);
        var progress = progressPolicy.fromApprovedOreums(approved);
        return new Snapshot(progress.approvedOreums(), progress.totalOreums(), badgePolicy.earnedFor(progress.approvedOreums()));
    }

    public record Snapshot(int approvedOreums, int totalOreums, List<Integer> earnedBadges) {}
}
