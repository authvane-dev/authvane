package com.company.uaa.service;

public interface MailDeliveryService {
    void deliver(MailMessage message) throws Exception;
}
