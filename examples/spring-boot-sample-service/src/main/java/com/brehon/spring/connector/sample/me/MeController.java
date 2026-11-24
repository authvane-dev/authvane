package com.brehon.spring.connector.sample.me;

import com.brehon.spring.connector.annotation.AuthenticatedOnly;
import com.brehon.spring.connector.security.BrehonPrincipal;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class MeController {

    @GetMapping("/me")
    @AuthenticatedOnly
    public BrehonPrincipal me(@AuthenticationPrincipal BrehonPrincipal principal) {
        return principal;
    }
}
