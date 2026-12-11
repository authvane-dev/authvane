package com.authvane.core.repository;

import com.authvane.core.model.MfaRecoveryCode;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface MfaRecoveryCodeRepository extends JpaRepository<MfaRecoveryCode, UUID> {

    List<MfaRecoveryCode> findByFactorIdAndUsedAtIsNull(UUID factorId);

    long countByFactorIdAndUsedAtIsNull(UUID factorId);

    void deleteByFactorId(UUID factorId);
}
