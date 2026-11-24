package com.authvane.core.service;

public interface AuditRetentionService {
    public int purgeExpiredEvents();
}
