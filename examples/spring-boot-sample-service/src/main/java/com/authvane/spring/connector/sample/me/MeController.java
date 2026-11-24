package com.authvane.spring.connector.sample.me;

import com.authvane.spring.connector.annotation.AuthenticatedOnly;
import com.authvane.spring.connector.security.AuthvanePrincipal;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class MeController {

    @GetMapping("/me")
    @AuthenticatedOnly
    public AuthvanePrincipal me(@AuthenticationPrincipal AuthvanePrincipal principal) {
        return principal;
    }
}
