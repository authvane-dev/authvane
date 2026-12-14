package dev.authvane.core.service.impl;

import dev.authvane.core.controller.ApiException;
import dev.authvane.core.controller.ErrorCode;
import dev.authvane.core.model.App;
import dev.authvane.core.model.AppStatus;
import dev.authvane.core.repository.AppRepository;
import dev.authvane.core.service.AppResolverService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AppResolverServiceImpl implements AppResolverService {

    private final AppRepository appRepository;

    @Transactional(readOnly = true)
    public App requireActiveBySlug(String appSlug) {
        if (appSlug == null || appSlug.isBlank()) {
            throw new ApiException(ErrorCode.NOT_FOUND, "Application not found");
        }

        return appRepository
                .findBySlug(appSlug)
                .filter(app -> app.getStatus() == AppStatus.ACTIVE)
                .orElseThrow(
                        () ->
                                new ApiException(
                                        ErrorCode.NOT_FOUND,
                                        "Application not found or inactive: " + appSlug));
    }
}
