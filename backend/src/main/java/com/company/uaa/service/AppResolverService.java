package com.company.uaa.service;

import com.company.uaa.model.App;

public interface AppResolverService {
    public App requireActiveBySlug(String appSlug);
}
