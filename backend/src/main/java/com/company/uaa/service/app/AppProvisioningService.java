package com.company.uaa.service.app;

import com.company.uaa.model.entity.App;
import java.util.UUID;

public interface AppProvisioningService {
    public App createApp(UUID appManagerId, String name, String slug);
}
