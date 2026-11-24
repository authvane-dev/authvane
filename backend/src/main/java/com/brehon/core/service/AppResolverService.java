package com.brehon.core.service;

import com.brehon.core.model.App;

public interface AppResolverService {
    public App requireActiveBySlug(String appSlug);
}
