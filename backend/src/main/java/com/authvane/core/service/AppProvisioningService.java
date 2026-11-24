package com.authvane.core.service;

import com.authvane.core.model.App;
import java.util.UUID;

public interface AppProvisioningService {
    public App createApp(UUID appManagerId, String name, String slug);
}
