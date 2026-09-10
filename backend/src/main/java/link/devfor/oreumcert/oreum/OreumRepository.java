package link.devfor.oreumcert.oreum;

import java.util.UUID;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface OreumRepository extends JpaRepository<Oreum, UUID>, JpaSpecificationExecutor<Oreum> {
    Optional<Oreum> findByIdAndStatus(UUID id, OreumStatus status);
}
