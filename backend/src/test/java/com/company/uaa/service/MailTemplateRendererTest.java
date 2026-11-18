package com.company.uaa.service.mail;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.company.uaa.service.mail.impl.MailTemplateServiceImpl;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

class MailTemplateRendererTest {

    private MailTemplateService renderer;

    @BeforeEach
    void setUp() {
        ClassLoaderTemplateResolver resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        resolver.setTemplateMode("HTML");
        resolver.setCharacterEncoding("UTF-8");

        SpringTemplateEngine templateEngine = new SpringTemplateEngine();
        templateEngine.setTemplateResolver(resolver);

        renderer = new MailTemplateServiceImpl(templateEngine);
    }

    @Test
    @DisplayName("Should successfully render layout template with supplied variables")
    void testRenderTemplate() {
        Map<String, Object> variables =
                Map.of(
                        "appName", "Test Application",
                        "message", "Welcome to our platform!",
                        "actionUrl", "https://example.com/verify",
                        "actionText", "Verify Your Account");

        String rendered = renderer.render("layout", variables);

        assertNotNull(rendered);
        assertTrue(rendered.contains("Test Application"));
        assertTrue(rendered.contains("Welcome to our platform!"));
        assertTrue(rendered.contains("https://example.com/verify"));
        assertTrue(rendered.contains("Verify Your Account"));
    }
}
