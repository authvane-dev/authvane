package com.company.uaa.service.mail;

public interface MailOutboxDispatcherService {
    int dispatchDue();

    int purgeFailed();
}
