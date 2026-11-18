package com.company.uaa.service.app;

import com.company.uaa.model.entity.App;

public interface AppResolverService {
    public App requireActiveBySlug(String appSlug);
}
