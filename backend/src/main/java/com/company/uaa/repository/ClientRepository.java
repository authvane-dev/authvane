package com.company.uaa.repository;

import com.company.uaa.model.entity.Client;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ClientRepository extends JpaRepository<Client, UUID> {

    Optional<Client> findByClientId(String clientId);

    Optional<Client> findByAppIdAndClientId(UUID appId, String clientId);

    List<Client> findByAppId(UUID appId);

    List<Client> findByAppIdAndClientTypeAndStatus(
            UUID appId,
            com.company.uaa.model.enums.ClientType clientType,
            com.company.uaa.model.enums.ClientStatus status);

    boolean existsByAppIdAndClientId(UUID appId, String clientId);
}
