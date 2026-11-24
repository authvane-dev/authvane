package com.brehon.core.service;

public interface MailOutboxDispatcherService {
    int dispatchDue();

    int purgeFailed();
}
