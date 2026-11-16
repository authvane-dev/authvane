package com.company.uaa.repository;

import com.company.uaa.model.entity.VerificationToken;
import com.company.uaa.model.enums.VerificationTokenType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface VerificationTokenRepository extends JpaRepository<VerificationToken, UUID> {

    Optional<VerificationToken> findByTokenHash(String tokenHash);

    Optional<VerificationToken> findByTokenHashAndTokenType(String tokenHash, VerificationTokenType tokenType);

    @Query("SELECT vt.id FROM VerificationToken vt WHERE vt.expiresAt < :threshold")
    List<UUID> findExpiredTokenIds(@Param("threshold") Instant threshold, Pageable pageable);

    @Modifying
    @Query("DELETE FROM VerificationToken vt WHERE vt.id IN :ids")
    int deleteByIds(@Param("ids") List<UUID> ids);
}
