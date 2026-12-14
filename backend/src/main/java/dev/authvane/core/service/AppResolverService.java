package dev.authvane.core.service;

import dev.authvane.core.model.App;

public interface AppResolverService {
    public App requireActiveBySlug(String appSlug);
}
