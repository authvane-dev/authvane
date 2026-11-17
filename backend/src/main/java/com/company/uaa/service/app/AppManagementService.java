package com.company.uaa.service.app;

import com.company.uaa.dto.app.AppResponse;
import com.company.uaa.dto.app.AppSummaryResponse;
import com.company.uaa.dto.app.CreateAppRequest;
import com.company.uaa.dto.app.UpdateAppRequest;
import com.company.uaa.model.entity.App;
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
