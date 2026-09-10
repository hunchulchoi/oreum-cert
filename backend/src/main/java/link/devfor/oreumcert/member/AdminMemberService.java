package link.devfor.oreumcert.member;

import java.time.Instant;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AdminMemberService {
    private final MemberRepository members;

    public AdminMemberService(MemberRepository members) {
        this.members = members;
    }

    @Transactional(readOnly = true)
    public Page<AdminMemberItem> list(MemberStatus status, Pageable pageable) {
        Page<Member> page = (status == null)
                ? members.findAll(pageable)
                : members.findByStatus(status, pageable);
        return page.map(AdminMemberItem::from);
    }

    @Transactional(readOnly = true)
    public AdminMemberItem detail(String userRef) {
        return members.findByUserRef(userRef)
                .map(AdminMemberItem::from)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "존재하지 않는 회원입니다."));
    }

    @Transactional
    public AdminMemberItem updateStatus(String userRef, MemberStatus newStatus, String reason, Instant now) {
        Member member = members.findByUserRef(userRef)
                .orElseGet(() -> members.save(Member.active(userRef, now)));

        if (newStatus == MemberStatus.SUSPENDED) {
            member.suspend(reason, now);
        } else {
            member.activate(now);
        }
        return AdminMemberItem.from(members.save(member));
    }

    public record AdminMemberItem(
            String userRef,
            MemberStatus status,
            String suspensionReason,
            Instant suspendedAt,
            Instant createdAt,
            Instant updatedAt
    ) {
        public static AdminMemberItem from(Member member) {
            return new AdminMemberItem(
                    member.getUserRef(),
                    member.getStatus(),
                    member.getSuspensionReason(),
                    member.getSuspendedAt(),
                    member.getCreatedAt(),
                    member.getUpdatedAt()
            );
        }
    }
}
