package com.authvane.core.dto;

import com.authvane.core.model.MfaPolicy;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MfaStatusResponse {
    private boolean enabled;
    private String method;
    private int recoveryCodesRemaining;
    private MfaPolicy policy;
}
