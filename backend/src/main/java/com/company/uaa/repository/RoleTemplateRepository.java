package com.company.uaa.repository;

import com.company.uaa.model.entity.RoleTemplate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface RoleTemplateRepository extends JpaRepository<RoleTemplate, UUID> {

    Optional<RoleTemplate> findByAppIdAndName(UUID appId, String name);

    List<RoleTemplate> findByAppId(UUID appId);

    boolean existsByAppIdAndName(UUID appId, String name);
}
