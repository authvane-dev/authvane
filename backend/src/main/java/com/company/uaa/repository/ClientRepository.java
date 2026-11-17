package com.company.uaa.repository;

import com.company.uaa.model.entity.Client;
import com.company.uaa.model.enums.ClientStatus;
import com.company.uaa.model.enums.ClientType;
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
            UUID appId, ClientType clientType, ClientStatus status);

    boolean existsByAppIdAndClientId(UUID appId, String clientId);
}
