package com.company.uaa.service;

import com.company.uaa.model.App;
import java.util.UUID;

public interface AppProvisioningService {
    public App createApp(UUID appManagerId, String name, String slug);
}
