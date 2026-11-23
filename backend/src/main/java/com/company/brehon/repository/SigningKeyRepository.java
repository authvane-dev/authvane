package com.company.brehon.repository;

import com.company.brehon.model.SigningKey;
import com.company.brehon.model.SigningKeyStatus;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface SigningKeyRepository extends JpaRepository<SigningKey, UUID> {

    Optional<SigningKey> findByAppIdAndStatus(UUID appId, SigningKeyStatus status);

    List<SigningKey> findByAppId(UUID appId);

    Page<SigningKey> findByAppId(UUID appId, Pageable pageable);

    List<SigningKey> findByAppIdOrderByCreatedAtDesc(UUID appId);

    Optional<SigningKey> findByAppIdIsNullAndStatus(SigningKeyStatus status);

    Optional<SigningKey> findByKid(String kid);

    List<SigningKey> findByAppIdAndStatusIn(UUID appId, Collection<SigningKeyStatus> statuses);

    List<SigningKey> findByAppIdIsNullAndStatusIn(Collection<SigningKeyStatus> statuses);

    List<SigningKey> findByStatus(SigningKeyStatus status);

    List<SigningKey> findByPrivateKeyEncryptedNotLike(String pattern);
}
