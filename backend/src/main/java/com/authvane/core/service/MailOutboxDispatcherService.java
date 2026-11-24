package com.authvane.core.service;

public interface MailOutboxDispatcherService {
    int dispatchDue();

    int purgeFailed();
}
