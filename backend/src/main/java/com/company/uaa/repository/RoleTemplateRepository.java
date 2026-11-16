package com.company.uaa.repository;

import com.company.uaa.model.entity.RoleTemplate;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface RoleTemplateRepository extends JpaRepository<RoleTemplate, UUID> {

    Optional<RoleTemplate> findByAppIdAndName(UUID appId, String name);

    List<RoleTemplate> findByAppId(UUID appId);

    boolean existsByAppIdAndName(UUID appId, String name);
}
