package com.company.brehon.service.impl;

import com.company.brehon.model.SigningKeyStatus;
import com.company.brehon.repository.SigningKeyRepository;
import com.company.brehon.service.PlatformKeyInitializerService;
import com.company.brehon.service.SigningKeyService;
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
