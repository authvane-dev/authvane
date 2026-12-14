package dev.authvane.core.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MfaSetupResponse {
    private String secret;
    private String otpauthUri;
    private String algorithm;
    private int digits;
    private int period;
}
