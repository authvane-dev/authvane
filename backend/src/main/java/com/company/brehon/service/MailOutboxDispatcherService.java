package com.company.brehon.service;

public interface MailOutboxDispatcherService {
    int dispatchDue();

    int purgeFailed();
}
