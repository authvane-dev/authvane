package com.authvane.core.service;

import com.authvane.core.model.App;

public interface AppResolverService {
    public App requireActiveBySlug(String appSlug);
}
