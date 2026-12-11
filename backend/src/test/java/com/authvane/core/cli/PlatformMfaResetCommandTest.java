package com.authvane.core.cli;

import static org.assertj.core.api.Assertions.assertThat;

import com.authvane.core.AuthvaneApplication;
import com.authvane.core.config.SchedulingConfig;
import com.authvane.core.config.SecurityConfig;
import com.authvane.core.model.AppManager;
import com.authvane.core.model.AppManagerStatus;
import com.authvane.core.model.AuditEvent;
import com.authvane.core.model.AuditEventType;
import com.authvane.core.model.MailOutboxMessage;
import com.authvane.core.model.MfaFactorStatus;
import com.authvane.core.model.MfaPolicy;
import com.authvane.core.repository.AppManagerRepository;
import com.authvane.core.repository.AuditEventRepository;
import com.authvane.core.repository.MailOutboxRepository;
import com.authvane.core.repository.MfaFactorRepository;
import com.authvane.core.service.MfaFactorService;
import com.authvane.core.service.MfaOwner;
import com.authvane.core.service.TotpParameters;
import com.authvane.core.service.TotpService;
import com.authvane.core.service.support.Base32;
import com.authvane.core.support.IntegrationTest;
import com.authvane.core.support.MutableClock;
import com.zaxxer.hikari.HikariDataSource;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

@IntegrationTest
class PlatformMfaResetCommandTest {

    @TestConfiguration
    static class ClockConfig {
        @Bean
        @Primary
        public MutableClock mutableClock() {
            return new MutableClock(Instant.now().truncatedTo(ChronoUnit.SECONDS));
        }
    }

    @Autowired private PlatformMfaResetCommand command;
    @Autowired private AppManagerRepository appManagerRepository;
    @Autowired private MfaFactorService mfaFactorService;
    @Autowired private MfaFactorRepository mfaFactorRepository;
    @Autowired private TotpService totpService;
    @Autowired private AuditEventRepository auditEventRepository;
    @Autowired private MailOutboxRepository mailOutboxRepository;
    @Autowired private MutableClock clock;
    @Autowired private DataSource dataSource;

    @BeforeEach
    void resetClock() {
        clock.setInstant(Instant.now().truncatedTo(ChronoUnit.SECONDS));
    }

    @Test
    void resetPlatformMfaRemovesFactorAuditsAndQueuesMail() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String email = "cli-mgr-" + suffix + "@example.com";
        AppManager manager =
                appManagerRepository.saveAndFlush(
                        AppManager.builder()
                                .email(email)
                                .firstName("Operator")
                                .lastName("Target")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        MfaOwner.AppManagerOwner owner = new MfaOwner.AppManagerOwner(manager.getId());
        MfaFactorService.MfaSetupResult setup =
                mfaFactorService.startSetup(owner, MfaPolicy.OPTIONAL);
        TotpParameters params = new TotpParameters("SHA1", 6, Duration.ofSeconds(30));
        long step = clock.instant().getEpochSecond() / 30L;
        String code = totpService.generate(params, Base32.decode(setup.secret()), step);
        mfaFactorService.confirm(owner, code);
        assertThat(mfaFactorService.hasActiveFactor(owner)).isTrue();

        int exitCode = command.execute(email.toUpperCase());

        assertThat(exitCode).isEqualTo(0);
        assertThat(mfaFactorService.hasActiveFactor(owner)).isFalse();
        assertThat(
                        mfaFactorRepository.findByAppManagerIdAndStatus(
                                manager.getId(), MfaFactorStatus.ACTIVE))
                .isEmpty();

        List<AuditEvent> audits =
                auditEventRepository.findAll().stream()
                        .filter(
                                e ->
                                        AuditEventType.MFA_DISABLED.name().equals(e.getEventType())
                                                && manager.getId().equals(e.getTargetId()))
                        .toList();
        assertThat(audits).hasSize(1);
        assertThat(audits.getFirst().getDetails()).containsEntry("reason", "OPERATOR_RESET");

        List<MailOutboxMessage> mails =
                mailOutboxRepository.findAll().stream()
                        .filter(
                                m ->
                                        email.equals(m.getRecipient())
                                                && "platform-mfa-disabled"
                                                        .equals(m.getTemplateName()))
                        .toList();
        assertThat(mails).hasSize(1);
    }

    @Test
    void resetPlatformMfaReturnsOneForUnknownOrDisabledAccount() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String email = "cli-nomfa-" + suffix + "@example.com";
        appManagerRepository.saveAndFlush(
                AppManager.builder()
                        .email(email)
                        .firstName("No")
                        .lastName("Mfa")
                        .status(AppManagerStatus.ACTIVE)
                        .build());

        assertThat(command.execute("")).isEqualTo(1);
        assertThat(command.execute("missing-" + suffix + "@example.com")).isEqualTo(1);
        assertThat(command.execute(email)).isEqualTo(1);
    }

    @Test
    void cliCommandRunnerReturnsTwoForUnknownCommand() {
        CliCommandRunner runner = new CliCommandRunner(command, "not-a-command", "");
        runner.run(new DefaultApplicationArguments());
        assertThat(runner.getExitCode()).isEqualTo(2);
    }

    @Test
    void commandModeStartsWithoutWebServerOrScheduler() {
        HikariDataSource hikari = (HikariDataSource) dataSource;
        SpringApplication app = new SpringApplication(AuthvaneApplication.class);
        app.setWebApplicationType(WebApplicationType.NONE);
        try (ConfigurableApplicationContext ctx =
                app.run(
                        "--authvane.cli.command=unknown-cmd",
                        "--spring.datasource.url=" + hikari.getJdbcUrl(),
                        "--spring.datasource.username=" + hikari.getUsername(),
                        "--spring.datasource.password=" + hikari.getPassword())) {
            assertThat(ctx.getBeansOfType(CliCommandRunner.class)).hasSize(1);
            assertThat(ctx.getBeansOfType(SchedulingConfig.class)).isEmpty();
            assertThat(ctx.getBeansOfType(SecurityConfig.class)).isEmpty();
            assertThat(SpringApplication.exit(ctx)).isEqualTo(2);
        }
    }
}
