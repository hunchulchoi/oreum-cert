package link.devfor.oreumcert.verification;

public final class VerificationStateMachine {
    public VerificationStatus transition(VerificationStatus current, VerificationStatus target, String reason) {
        boolean allowed = switch (current) {
            case UPLOADED -> target == VerificationStatus.PROCESSING;
            case PROCESSING -> target == VerificationStatus.REVIEW_PENDING;
            case REVIEW_PENDING -> target == VerificationStatus.APPROVED || target == VerificationStatus.REJECTED;
            case APPROVED, REJECTED -> target == VerificationStatus.REVIEW_PENDING;
        };
        if (!allowed) throw new IllegalArgumentException("허용되지 않는 인증 상태 전이입니다.");
        if ((current == VerificationStatus.REVIEW_PENDING || current == VerificationStatus.APPROVED || current == VerificationStatus.REJECTED)
                && (reason == null || reason.isBlank())) {
            throw new IllegalArgumentException("검토 또는 재심사 사유가 필요합니다.");
        }
        return target;
    }
}
