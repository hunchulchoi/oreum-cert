package link.devfor.oreumcert.location;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LocationChallengeRepository extends JpaRepository<LocationChallenge, UUID> {
    Optional<LocationChallenge> findByNonceHashAndUserRef(String nonceHash, String userRef);
    long countByOreumId(UUID oreumId);
}
