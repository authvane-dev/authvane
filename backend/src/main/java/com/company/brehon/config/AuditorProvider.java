package com.company.brehon.config;

import com.company.brehon.service.ActorContextService;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.AuditorAware;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class AuditorProvider implements AuditorAware<String> {

    private final ActorContextService actorContext;

    @Override
    public Optional<String> getCurrentAuditor() {
        return Optional.of(actorContext.getCurrentActor());
    }
}
