package com.company.brehon.service.impl;

import com.company.brehon.controller.ApiException;
import com.company.brehon.controller.ErrorCode;
import com.company.brehon.model.App;
import com.company.brehon.model.AppStatus;
import com.company.brehon.repository.AppRepository;
import com.company.brehon.service.AppResolverService;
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
