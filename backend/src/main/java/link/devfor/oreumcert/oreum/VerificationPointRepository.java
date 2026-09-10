package link.devfor.oreumcert.oreum;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface VerificationPointRepository extends JpaRepository<VerificationPoint, UUID> {
    Optional<VerificationPoint> findByOreumIdAndActiveTrue(UUID oreumId);
    List<VerificationPoint> findByOreumId(UUID oreumId);
}
