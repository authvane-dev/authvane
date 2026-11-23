package com.company.brehon.service;

import com.company.brehon.dto.AppResponse;
import com.company.brehon.dto.AppSummaryResponse;
import com.company.brehon.dto.CreateAppRequest;
import com.company.brehon.dto.PagedResponse;
import com.company.brehon.dto.UpdateAppRequest;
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
