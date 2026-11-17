package com.company.uaa.service.token.impl;

import com.company.uaa.model.entity.*;
import com.company.uaa.model.enums.*;
import com.company.uaa.repository.*;
import com.company.uaa.service.token.SessionStateCheckerService;
import com.company.uaa.service.token.SessionSubject;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class SessionStateCheckerServiceImpl implements SessionStateCheckerService {

    private final UserRepository userRepository;
    private final TenantRepository tenantRepository;
    private final AppRepository appRepository;
    private final ClientRepository clientRepository;
    private final AppManagerRepository appManagerRepository;

    @Transactional(readOnly = true)
    public Optional<RevocationReason> check(SessionSubject subject) {
        if (subject instanceof SessionSubject.UserSession userSession) {
            Optional<User> user = userRepository.findById(userSession.userId());
            if (user.isEmpty() || user.get().getStatus() != UserStatus.ACTIVE) {
                return Optional.of(RevocationReason.ACCOUNT_DISABLED);
            }

            Optional<Tenant> tenant = tenantRepository.findById(userSession.tenantId());
            if (tenant.isEmpty() || tenant.get().getStatus() != TenantStatus.ACTIVE) {
                return Optional.of(RevocationReason.TENANT_DISABLED);
            }

            Optional<App> app = appRepository.findById(userSession.appId());
            if (app.isEmpty() || app.get().getStatus() != AppStatus.ACTIVE) {
                return Optional.of(RevocationReason.APP_DISABLED);
            }

            Optional<Client> client = clientRepository.findById(userSession.clientId());
            if (client.isEmpty() || client.get().getStatus() != ClientStatus.ACTIVE) {
                return Optional.of(RevocationReason.CLIENT_DISABLED);
            }

            return Optional.empty();
        } else if (subject instanceof SessionSubject.AppManagerSession managerSession) {
            Optional<AppManager> manager =
                    appManagerRepository.findById(managerSession.appManagerId());
            if (manager.isEmpty() || manager.get().getStatus() != AppManagerStatus.ACTIVE) {
                return Optional.of(RevocationReason.ACCOUNT_DISABLED);
            }
            return Optional.empty();
        }

        return Optional.empty();
    }
}
