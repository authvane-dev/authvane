package dev.authvane.core.service;

import dev.authvane.core.dto.AppResponse;
import dev.authvane.core.dto.AppSummaryResponse;
import dev.authvane.core.dto.AppTurnstileRequest;
import dev.authvane.core.dto.CreateAppRequest;
import dev.authvane.core.dto.PagedResponse;
import dev.authvane.core.dto.UpdateAppRequest;
import java.util.UUID;
import org.springframework.data.domain.Pageable;

public interface AppManagementService {
    public PagedResponse<AppSummaryResponse> listAppsForCurrentManager(Pageable pageable);

    public AppResponse getApp(UUID appId);

    public AppResponse createApp(CreateAppRequest request);

    public AppResponse updateApp(UUID appId, UpdateAppRequest request);

    public void disableApp(UUID appId);

    public void enableApp(UUID appId);

    public void configureTurnstile(UUID appId, AppTurnstileRequest request);

    public void removeTurnstile(UUID appId);
}
