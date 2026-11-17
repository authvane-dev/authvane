package com.company.uaa.service.app.impl;

import com.company.uaa.controller.error.ApiException;
import com.company.uaa.controller.error.ErrorCode;
import com.company.uaa.model.entity.App;
import com.company.uaa.model.enums.AppStatus;
import com.company.uaa.repository.AppRepository;
import com.company.uaa.service.app.AppResolverService;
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
