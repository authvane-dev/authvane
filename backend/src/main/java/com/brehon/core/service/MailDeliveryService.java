package com.brehon.core.service;

public interface MailDeliveryService {
    void deliver(MailMessage message) throws Exception;
}
