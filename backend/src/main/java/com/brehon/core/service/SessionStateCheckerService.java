package com.brehon.core.service;

import com.brehon.core.model.RevocationReason;
import java.util.Optional;

public interface SessionStateCheckerService {
    public Optional<RevocationReason> check(SessionSubject subject);
}
