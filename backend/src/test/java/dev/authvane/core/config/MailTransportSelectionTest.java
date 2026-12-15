package dev.authvane.core.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import dev.authvane.core.service.MailDeliveryService;
import dev.authvane.core.service.MailTemplateService;
import dev.authvane.core.service.impl.LogMailDeliveryServiceImpl;
import dev.authvane.core.service.impl.SmtpMailDeliveryServiceImpl;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mail.javamail.JavaMailSender;

class MailTransportSelectionTest {

    private final ApplicationContextRunner contextRunner =
            new ApplicationContextRunner()
                    .withUserConfiguration(
                            StubDependenciesConfig.class,
                            SmtpMailDeliveryServiceImpl.class,
                            LogMailDeliveryServiceImpl.class);

    @Test
    void selectsLogMailDeliveryWhenMailHostIsEmpty() {
        contextRunner
                .withPropertyValues("spring.mail.host=")
                .run(
                        context -> {
                            assertThat(context).hasSingleBean(MailDeliveryService.class);
                            assertThat(context).hasSingleBean(LogMailDeliveryServiceImpl.class);
                            assertThat(context)
                                    .doesNotHaveBean(SmtpMailDeliveryServiceImpl.class);
                        });
    }

    @Test
    void selectsSmtpMailDeliveryWhenMailHostIsSet() {
        contextRunner
                .withPropertyValues("spring.mail.host=localhost")
                .run(
                        context -> {
                            assertThat(context).hasSingleBean(MailDeliveryService.class);
                            assertThat(context).hasSingleBean(SmtpMailDeliveryServiceImpl.class);
                            assertThat(context)
                                    .doesNotHaveBean(LogMailDeliveryServiceImpl.class);
                        });
    }

    @Configuration
    static class StubDependenciesConfig {
        @Bean
        JavaMailSender javaMailSender() {
            return mock(JavaMailSender.class);
        }

        @Bean
        MailTemplateService mailTemplateService() {
            return mock(MailTemplateService.class);
        }
    }
}
