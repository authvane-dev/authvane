package com.company.brehon.repository;

import com.company.brehon.model.RoleTemplate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface RoleTemplateRepository extends JpaRepository<RoleTemplate, UUID> {

    Optional<RoleTemplate> findByAppIdAndName(UUID appId, String name);

    List<RoleTemplate> findByAppId(UUID appId);

    Page<RoleTemplate> findByAppId(UUID appId, Pageable pageable);

    boolean existsByAppIdAndName(UUID appId, String name);
}
