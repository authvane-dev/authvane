package dev.authvane.core.repository;

import dev.authvane.core.model.IdentityProvider;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface IdentityProviderRepository extends JpaRepository<IdentityProvider, UUID> {

    List<IdentityProvider> findAllByAppIdOrderByCreatedAtAsc(UUID appId);

    List<IdentityProvider> findAllByAppIdAndEnabledTrueOrderByCreatedAtAsc(UUID appId);

    Optional<IdentityProvider> findByIdAndAppId(UUID id, UUID appId);

    Optional<IdentityProvider> findByAppIdAndAlias(UUID appId, String alias);

    boolean existsByAppIdAndAlias(UUID appId, String alias);
}
