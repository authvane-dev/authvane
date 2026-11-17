package com.company.uaa.repository;

import com.company.uaa.model.entity.AppMembership;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface AppMembershipRepository extends JpaRepository<AppMembership, UUID> {

    Optional<AppMembership> findByAppIdAndAppManagerId(UUID appId, UUID appManagerId);

    List<AppMembership> findByAppId(UUID appId);

    List<AppMembership> findByAppIdOrderByCreatedAtAsc(UUID appId);

    @org.springframework.data.jpa.repository.Query(
            "SELECT m FROM AppMembership m JOIN FETCH m.appManager WHERE m.app.id = :appId ORDER BY m.createdAt ASC")
    List<AppMembership> findByAppIdWithManagerOrderByCreatedAtAsc(
            @org.springframework.data.repository.query.Param("appId") UUID appId);

    List<AppMembership> findByAppManagerId(UUID appManagerId);

    List<AppMembership> findByAppManagerIdAndStatus(
            UUID appManagerId, com.company.uaa.model.enums.AppMembershipStatus status);

    @org.springframework.data.jpa.repository.Query(
            "SELECT m FROM AppMembership m JOIN FETCH m.app WHERE m.appManager.id = :managerId AND m.status = 'ACTIVE'")
    List<AppMembership> findActiveWithAppByAppManagerId(
            @org.springframework.data.repository.query.Param("managerId") UUID managerId);

    Optional<AppMembership> findByAppIdAndPrimaryOwnerTrue(UUID appId);

    boolean existsByAppIdAndPrimaryOwnerTrue(UUID appId);
}
