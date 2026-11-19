package com.company.uaa.service;

import com.company.uaa.dto.AppResponse;
import com.company.uaa.dto.AppSummaryResponse;
import com.company.uaa.dto.CreateAppRequest;
import com.company.uaa.dto.PagedResponse;
import com.company.uaa.dto.UpdateAppRequest;
import java.util.UUID;
import org.springframework.data.domain.Pageable;

public interface AppManagementService {
    public PagedResponse<AppSummaryResponse> listAppsForCurrentManager(Pageable pageable);

    public AppResponse getApp(UUID appId);

    public AppResponse createApp(CreateAppRequest request);

    public AppResponse updateApp(UUID appId, UpdateAppRequest request);

    public void disableApp(UUID appId);

    public void enableApp(UUID appId);
}
