package dev.authvane.core.repository;

import dev.authvane.core.model.UserIdentity;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface UserIdentityRepository extends JpaRepository<UserIdentity, UUID> {

    Optional<UserIdentity> findByIdentityProviderIdAndProviderSubject(
            UUID identityProviderId, String providerSubject);

    Optional<UserIdentity> findByUserIdAndIdentityProviderId(UUID userId, UUID identityProviderId);

    long countByIdentityProviderId(UUID identityProviderId);

    @Query(
            """
        SELECT ui.identityProvider.id, COUNT(ui)
        FROM UserIdentity ui
        WHERE ui.app.id = :appId
        GROUP BY ui.identityProvider.id
    """)
    List<Object[]> countByAppIdGroupedByProvider(@Param("appId") UUID appId);
}
