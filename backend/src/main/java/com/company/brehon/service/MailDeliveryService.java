package com.company.brehon.service;

public interface MailDeliveryService {
    void deliver(MailMessage message) throws Exception;
}
