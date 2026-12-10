package com.authvane.core.service;

import com.authvane.core.model.MailThrottleCategory;
import com.authvane.core.model.MailThrottleScope;

public interface MailThrottleService {

    boolean tryAcquire(MailThrottleScope scope, MailThrottleCategory category, String email);
}
