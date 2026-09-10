package link.devfor.oreumcert.member;

import org.springframework.stereotype.Component;

@Component
public class MemberStatusGuard {
    private final MemberRepository members;

    public MemberStatusGuard(MemberRepository members) {
        this.members = members;
    }

    public void requireActive(String userRef) {
        if (userRef == null || userRef.isBlank()) {
            return;
        }
        members.findByUserRef(userRef).ifPresent(member -> {
            if (member.isSuspended()) {
                String reason = member.getSuspensionReason();
                String message = (reason != null && !reason.isBlank())
                        ? "이용이 정지된 회원입니다: " + reason
                        : "이용이 정지된 회원입니다.";
                throw new MemberSuspendedException(message);
            }
        });
    }
}
