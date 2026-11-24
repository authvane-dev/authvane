package com.brehon.core.service;

public interface AuditRetentionService {
    public int purgeExpiredEvents();
}
