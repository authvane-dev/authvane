package dev.authvane.core.service;

import dev.authvane.core.model.RevocationReason;
import java.util.Optional;

public interface SessionStateCheckerService {
    public Optional<RevocationReason> check(SessionSubject subject);
}
