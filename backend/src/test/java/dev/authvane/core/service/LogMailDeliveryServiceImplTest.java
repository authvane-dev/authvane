package dev.authvane.core.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import dev.authvane.core.service.impl.LogMailDeliveryServiceImpl;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

@ExtendWith(OutputCaptureExtension.class)
class LogMailDeliveryServiceImplTest {

    private final LogMailDeliveryServiceImpl service = new LogMailDeliveryServiceImpl();

    @Test
    void deliver_platformTemplate_logsActionUrlAndMasksRecipient(CapturedOutput output) {
        String actionUrl = "https://console.example.com/platform/verify-email?token=secret-token";
        MailMessage message =
                new MailMessage(
                        "jane.doe@example.com",
                        "Authvane Platform",
                        "Verify your Authvane Platform account",
                        "platform-verify-email",
                        Map.of("actionUrl", actionUrl, "userName", "Jane"));

        assertThatCode(() -> service.deliver(message)).doesNotThrowAnyException();

        assertThat(output.getOut())
                .contains("Verify your Authvane Platform account")
                .contains("j***@example.com")
                .contains("actionUrl=" + actionUrl)
                .doesNotContain("jane.doe@example.com");
    }

    @Test
    void deliver_appTemplate_omitsLinksAndMasksRecipient(CapturedOutput output) {
        String actionUrl = "https://app.example.com/verify?token=end-user-secret";
        MailMessage message =
                new MailMessage(
                        "end.user@customer.com",
                        "Acme App",
                        "Verify your account",
                        "app-verify-email.html",
                        Map.of("actionUrl", actionUrl));

        assertThatCode(() -> service.deliver(message)).doesNotThrowAnyException();

        assertThat(output.getOut())
                .contains("app-verify-email.html")
                .contains("e***@customer.com")
                .doesNotContain(actionUrl)
                .doesNotContain("end-user-secret")
                .doesNotContain("end.user@customer.com");
    }
}
