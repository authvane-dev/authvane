package com.company.uaa.repository;

import com.company.uaa.model.entity.App;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface AppRepository extends JpaRepository<App, UUID> {

    Optional<App> findBySlug(String slug);

    boolean existsBySlug(String slug);
}
