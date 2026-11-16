package com.company.uaa.repository;

import com.company.uaa.model.entity.AppMembership;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface AppMembershipRepository extends JpaRepository<AppMembership, UUID> {

    Optional<AppMembership> findByAppIdAndAppManagerId(UUID appId, UUID appManagerId);

    List<AppMembership> findByAppId(UUID appId);

    List<AppMembership> findByAppManagerId(UUID appManagerId);

    Optional<AppMembership> findByAppIdAndPrimaryOwnerTrue(UUID appId);

    boolean existsByAppIdAndPrimaryOwnerTrue(UUID appId);
}
