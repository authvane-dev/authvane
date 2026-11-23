package com.company.brehon.config;

import java.time.Clock;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.auditing.DateTimeProvider;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

@Configuration
@EnableJpaAuditing(auditorAwareRef = "auditorProvider", dateTimeProviderRef = "dateTimeProvider")
@RequiredArgsConstructor
public class JpaAuditingConfig {

    private final Clock clock;

    @Bean
    public DateTimeProvider dateTimeProvider() {
        return () -> Optional.of(clock.instant());
    }
}
