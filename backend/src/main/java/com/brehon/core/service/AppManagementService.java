package com.brehon.core.service;

import com.brehon.core.dto.AppResponse;
import com.brehon.core.dto.AppSummaryResponse;
import com.brehon.core.dto.CreateAppRequest;
import com.brehon.core.dto.PagedResponse;
import com.brehon.core.dto.UpdateAppRequest;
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
