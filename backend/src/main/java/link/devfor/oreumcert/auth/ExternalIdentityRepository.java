package link.devfor.oreumcert.auth;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ExternalIdentityRepository extends JpaRepository<ExternalIdentity, java.util.UUID> {
    Optional<ExternalIdentity> findByProviderAndProviderSubject(AuthProvider provider, String providerSubject);
}
