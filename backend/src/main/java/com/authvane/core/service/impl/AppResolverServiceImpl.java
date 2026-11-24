package com.authvane.core.service.impl;

import com.authvane.core.controller.ApiException;
import com.authvane.core.controller.ErrorCode;
import com.authvane.core.model.App;
import com.authvane.core.model.AppStatus;
import com.authvane.core.repository.AppRepository;
import com.authvane.core.service.AppResolverService;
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
