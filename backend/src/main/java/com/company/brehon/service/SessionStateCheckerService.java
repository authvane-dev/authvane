package com.company.brehon.service;

import com.company.brehon.model.RevocationReason;
import java.util.Optional;

public interface SessionStateCheckerService {
    public Optional<RevocationReason> check(SessionSubject subject);
}
