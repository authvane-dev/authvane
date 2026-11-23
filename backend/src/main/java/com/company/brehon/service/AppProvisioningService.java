package com.company.brehon.service;

import com.company.brehon.model.App;
import java.util.UUID;

public interface AppProvisioningService {
    public App createApp(UUID appManagerId, String name, String slug);
}
