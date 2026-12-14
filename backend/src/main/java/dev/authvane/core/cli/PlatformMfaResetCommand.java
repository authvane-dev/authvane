package dev.authvane.core.cli;

import dev.authvane.core.config.AuthvaneProperties;
import dev.authvane.core.model.AppManager;
import dev.authvane.core.repository.AppManagerRepository;
import dev.authvane.core.service.MailMessage;
import dev.authvane.core.service.MailService;
import dev.authvane.core.service.MfaFactorService;
import dev.authvane.core.service.MfaOwner;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Operator command that resets an App Manager's MFA factor without requiring a code. */
@Component
@RequiredArgsConstructor
public class PlatformMfaResetCommand {

    private final AppManagerRepository appManagerRepository;
    private final MfaFactorService mfaFactorService;
    private final MailService mailService;
    private final AuthvaneProperties properties;

    @Transactional
    public int execute(String rawEmail) {
        if (rawEmail == null || rawEmail.isBlank()) {
            System.out.println("Missing required option: --authvane.cli.email");
            return 1;
        }

        String normalizedEmail = rawEmail.trim().toLowerCase();
        Optional<AppManager> managerOpt = appManagerRepository.findByEmail(normalizedEmail);
        if (managerOpt.isEmpty()) {
            System.out.println("No App Manager found with email: " + normalizedEmail);
            return 1;
        }

        AppManager manager = managerOpt.get();
        boolean removed =
                mfaFactorService.reset(
                        new MfaOwner.AppManagerOwner(manager.getId()), "OPERATOR_RESET");
        if (!removed) {
            System.out.println("App Manager does not have MFA enabled: " + normalizedEmail);
            return 1;
        }

        String firstName =
                manager.getFirstName() != null && !manager.getFirstName().isBlank()
                        ? manager.getFirstName()
                        : "there";
        mailService.send(
                new MailMessage(
                        manager.getEmail(),
                        properties.getMail().getPlatformName(),
                        "Two-step verification turned off",
                        "platform-mfa-disabled",
                        Map.of(
                                "firstName",
                                firstName,
                                "platformName",
                                properties.getMail().getPlatformName(),
                                "reason",
                                "OPERATOR_RESET")));

        System.out.println("Reset MFA for App Manager: " + normalizedEmail);
        return 0;
    }
}
