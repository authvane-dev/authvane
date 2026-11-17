package com.company.uaa.service.token;

import com.company.uaa.model.enums.RevocationReason;

import java.util.Optional;

public interface SessionStateCheckerService {
    public Optional<RevocationReason> check(SessionSubject subject);
}
