package com.authvane.core.service;

public interface MailDeliveryService {
    void deliver(MailMessage message) throws Exception;
}
