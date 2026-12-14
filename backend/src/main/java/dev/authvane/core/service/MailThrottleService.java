package dev.authvane.core.service;

import dev.authvane.core.model.MailThrottleCategory;
import dev.authvane.core.model.MailThrottleScope;

public interface MailThrottleService {

    boolean tryAcquire(MailThrottleScope scope, MailThrottleCategory category, String email);
}
