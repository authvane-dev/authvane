package com.company.uaa.service;

import com.company.uaa.model.RevocationReason;
import java.util.Optional;

public interface SessionStateCheckerService {
    public Optional<RevocationReason> check(SessionSubject subject);
}
