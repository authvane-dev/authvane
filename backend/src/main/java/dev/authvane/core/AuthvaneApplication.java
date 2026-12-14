package dev.authvane.core;

import java.util.Arrays;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.context.ConfigurableApplicationContext;

@SpringBootApplication
@ConfigurationPropertiesScan
public class AuthvaneApplication {

    public static void main(String[] args) {
        if (isCliCommandMode(args)) {
            SpringApplication app = new SpringApplication(AuthvaneApplication.class);
            app.setWebApplicationType(WebApplicationType.NONE);
            ConfigurableApplicationContext ctx = app.run(args);
            int exitCode = SpringApplication.exit(ctx);
            System.exit(exitCode);
            return;
        }
        SpringApplication.run(AuthvaneApplication.class, args);
    }

    static boolean isCliCommandMode(String[] args) {
        if (args != null
                && Arrays.stream(args)
                        .anyMatch(
                                a ->
                                        a != null
                                                && a.startsWith("--authvane.cli.command=")
                                                && a.length()
                                                        > "--authvane.cli.command=".length())) {
            return true;
        }
        String sysProp = System.getProperty("authvane.cli.command");
        if (sysProp != null && !sysProp.isBlank()) {
            return true;
        }
        String env = System.getenv("AUTHVANE_CLI_COMMAND");
        return env != null && !env.isBlank();
    }
}
