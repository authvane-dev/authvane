package com.authvane.core.service;

import com.authvane.core.model.RevocationReason;
import java.util.Optional;

public interface SessionStateCheckerService {
    public Optional<RevocationReason> check(SessionSubject subject);
}
