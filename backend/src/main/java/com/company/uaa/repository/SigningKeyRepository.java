package com.company.uaa.repository;

import com.company.uaa.model.entity.SigningKey;
import com.company.uaa.model.enums.SigningKeyStatus;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface SigningKeyRepository extends JpaRepository<SigningKey, UUID> {

    Optional<SigningKey> findByAppIdAndStatus(UUID appId, SigningKeyStatus status);

    List<SigningKey> findByAppId(UUID appId);

    List<SigningKey> findByAppIdOrderByCreatedAtDesc(UUID appId);

    Optional<SigningKey> findByAppIdIsNullAndStatus(SigningKeyStatus status);

    Optional<SigningKey> findByKid(String kid);

    List<SigningKey> findByAppIdAndStatusIn(
            UUID appId, java.util.Collection<SigningKeyStatus> statuses);

    List<SigningKey> findByAppIdIsNullAndStatusIn(java.util.Collection<SigningKeyStatus> statuses);

    List<SigningKey> findByStatus(SigningKeyStatus status);

    List<SigningKey> findByPrivateKeyEncryptedNotLike(String pattern);
}
