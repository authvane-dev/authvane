package dev.authvane.core.service;

public interface AuditRetentionService {
    public int purgeExpiredEvents();
}
