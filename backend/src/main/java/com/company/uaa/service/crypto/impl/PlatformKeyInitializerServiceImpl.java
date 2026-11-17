package com.company.uaa.service.crypto.impl;

import com.company.uaa.model.enums.SigningKeyStatus;
import com.company.uaa.repository.SigningKeyRepository;
import com.company.uaa.service.crypto.PlatformKeyInitializerService;
import com.company.uaa.service.crypto.SigningKeyService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@Order(10)
@RequiredArgsConstructor
public class PlatformKeyInitializerServiceImpl
        implements PlatformKeyInitializerService, ApplicationRunner {

    private final SigningKeyRepository signingKeyRepository;
    private final SigningKeyService signingKeyService;

    @Override
    public void run(ApplicationArguments args) {
        boolean hasActivePlatformKey =
                signingKeyRepository
                        .findByAppIdIsNullAndStatus(SigningKeyStatus.ACTIVE)
                        .isPresent();

        if (!hasActivePlatformKey) {
            log.info(
                    "No active platform signing key found. Initializing a new 2048-bit RSA platform key...");
            signingKeyService.createActiveKey(null);
        } else {
            log.info("Active platform signing key already exists.");
        }
    }
}
