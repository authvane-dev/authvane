package com.company.uaa.dto.signingkey;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class JwkKeyDto {
    private String kty;
    private String use;
    private String kid;
    private String alg;
    private String n;
    private String e;
}
