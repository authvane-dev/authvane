package dev.authvane.core.repository;

import dev.authvane.core.model.Client;
import dev.authvane.core.model.ClientStatus;
import dev.authvane.core.model.ClientType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ClientRepository extends JpaRepository<Client, UUID> {

    Optional<Client> findByClientId(String clientId);

    Optional<Client> findByAppIdAndClientId(UUID appId, String clientId);

    List<Client> findByAppId(UUID appId);

    Page<Client> findByAppId(UUID appId, Pageable pageable);

    List<Client> findByAppIdAndClientTypeAndStatus(
            UUID appId, ClientType clientType, ClientStatus status);

    boolean existsByAppIdAndClientId(UUID appId, String clientId);
}
