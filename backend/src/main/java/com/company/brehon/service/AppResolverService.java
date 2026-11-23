package com.company.brehon.service;

import com.company.brehon.model.App;

public interface AppResolverService {
    public App requireActiveBySlug(String appSlug);
}
