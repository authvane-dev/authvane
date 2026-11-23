package com.company.brehon.repository;

import com.company.brehon.model.AppMembership;
import com.company.brehon.model.AppMembershipStatus;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface AppMembershipRepository extends JpaRepository<AppMembership, UUID> {

    Optional<AppMembership> findByAppIdAndAppManagerId(UUID appId, UUID appManagerId);

    List<AppMembership> findByAppId(UUID appId);

    List<AppMembership> findByAppIdOrderByCreatedAtAsc(UUID appId);

    @Query(
            value = "SELECT m FROM AppMembership m JOIN FETCH m.appManager WHERE m.app.id = :appId",
            countQuery = "SELECT COUNT(m) FROM AppMembership m WHERE m.app.id = :appId")
    Page<AppMembership> findByAppIdWithManager(@Param("appId") UUID appId, Pageable pageable);

    @Query(
            "SELECT m FROM AppMembership m JOIN FETCH m.appManager WHERE m.app.id = :appId ORDER BY m.createdAt ASC")
    List<AppMembership> findByAppIdWithManagerOrderByCreatedAtAsc(@Param("appId") UUID appId);

    List<AppMembership> findByAppManagerId(UUID appManagerId);

    List<AppMembership> findByAppManagerIdAndStatus(UUID appManagerId, AppMembershipStatus status);

    @Query(
            value =
                    "SELECT m FROM AppMembership m JOIN FETCH m.app WHERE m.appManager.id = :managerId AND m.status = 'ACTIVE'",
            countQuery =
                    "SELECT COUNT(m) FROM AppMembership m WHERE m.appManager.id = :managerId AND m.status = 'ACTIVE'")
    Page<AppMembership> findActiveWithAppByAppManagerId(
            @Param("managerId") UUID managerId, Pageable pageable);

    @Query(
            "SELECT m FROM AppMembership m JOIN FETCH m.app WHERE m.appManager.id = :managerId AND m.status = 'ACTIVE'")
    List<AppMembership> findActiveWithAppByAppManagerId(@Param("managerId") UUID managerId);

    Optional<AppMembership> findByAppIdAndPrimaryOwnerTrue(UUID appId);

    boolean existsByAppIdAndPrimaryOwnerTrue(UUID appId);
}
