package dev.authvane.core.service;

public interface MailDeliveryService {
    void deliver(MailMessage message) throws Exception;
}
