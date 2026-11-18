package com.company.uaa.service;

public interface MailOutboxDispatcherService {
    int dispatchDue();

    int purgeFailed();
}
