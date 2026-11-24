package com.brehon.core.service.impl;

import com.brehon.core.controller.ApiException;
import com.brehon.core.controller.ErrorCode;
import com.brehon.core.model.App;
import com.brehon.core.model.AppStatus;
import com.brehon.core.repository.AppRepository;
import com.brehon.core.service.AppResolverService;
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
