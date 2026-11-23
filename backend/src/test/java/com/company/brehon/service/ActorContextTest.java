package com.company.brehon.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.company.brehon.service.impl.ActorContextServiceImpl;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.context.SecurityContextHolder;

class ActorContextTest {

    private ActorContextService actorContext;

    @BeforeEach
    void setUp() {
        actorContext = new ActorContextServiceImpl();
        SecurityContextHolder.clearContext();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("Should return SYSTEM when there is no authentication in SecurityContext")
    void shouldReturnSystemWhenNoAuthentication() {
        String actor = actorContext.getCurrentActor();
        assertEquals("SYSTEM", actor);
    }
}
