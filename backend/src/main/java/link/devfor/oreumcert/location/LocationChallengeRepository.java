package link.devfor.oreumcert.location;

import java.util.Optional;
import java.util.UUID;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LocationChallengeRepository extends JpaRepository<LocationChallenge, UUID> {
    Optional<LocationChallenge> findByNonceHashAndUserRef(String nonceHash, String userRef);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select challenge from LocationChallenge challenge where challenge.nonceHash = :nonceHash and challenge.userRef = :userRef")
    Optional<LocationChallenge> findByNonceHashAndUserRefForUpdate(
            @Param("nonceHash") String nonceHash, @Param("userRef") String userRef);
    long countByOreumId(UUID oreumId);
}
