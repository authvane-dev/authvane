package com.company.uaa.service;

import com.company.uaa.dto.AppResponse;
import com.company.uaa.dto.AppSummaryResponse;
import com.company.uaa.dto.CreateAppRequest;
import com.company.uaa.dto.UpdateAppRequest;
import java.util.List;
import java.util.UUID;

public interface AppManagementService {
    public List<AppSummaryResponse> listAppsForCurrentManager();

    public AppResponse getApp(UUID appId);

    public AppResponse createApp(CreateAppRequest request);

    public AppResponse updateApp(UUID appId, UpdateAppRequest request);

    public void disableApp(UUID appId);

    public void enableApp(UUID appId);
}
