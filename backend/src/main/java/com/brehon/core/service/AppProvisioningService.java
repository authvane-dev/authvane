package com.brehon.core.service;

import com.brehon.core.model.App;
import java.util.UUID;

public interface AppProvisioningService {
    public App createApp(UUID appManagerId, String name, String slug);
}
