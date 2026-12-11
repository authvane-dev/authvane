package com.authvane.core.cli;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.ExitCodeGenerator;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Dispatches operator CLI commands when {@code authvane.cli.command} is set. */
@Component
@ConditionalOnProperty(name = "authvane.cli.command")
public class CliCommandRunner implements ApplicationRunner, ExitCodeGenerator {

    private static final String CMD_RESET_PLATFORM_MFA = "reset-platform-mfa";

    private final PlatformMfaResetCommand platformMfaResetCommand;
    private final String command;
    private final String email;

    private int exitCode = 0;

    public CliCommandRunner(
            PlatformMfaResetCommand platformMfaResetCommand,
            @Value("${authvane.cli.command}") String command,
            @Value("${authvane.cli.email:}") String email) {
        this.platformMfaResetCommand = platformMfaResetCommand;
        this.command = command;
        this.email = email;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (CMD_RESET_PLATFORM_MFA.equals(command)) {
            this.exitCode = platformMfaResetCommand.execute(email);
        } else {
            System.out.println(
                    "Unknown command: " + command + ". Known commands: " + CMD_RESET_PLATFORM_MFA);
            this.exitCode = 2;
        }
    }

    @Override
    public int getExitCode() {
        return exitCode;
    }
}
