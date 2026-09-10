package link.devfor.oreumcert.member;

import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MemberRepository extends JpaRepository<Member, String> {
    Optional<Member> findByUserRef(String userRef);
    Page<Member> findByStatus(MemberStatus status, Pageable pageable);
}
