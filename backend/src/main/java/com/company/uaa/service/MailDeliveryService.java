package com.company.uaa.service.mail;

public interface MailDeliveryService {
    void deliver(MailMessage message) throws Exception;
}
