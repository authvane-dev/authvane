package com.company.uaa.dto;

import java.util.UUID;

public record TenantDto(
        UUID id,
        UUID appId,
        String slug,
        String name,
        String status,
        boolean selfRegistrationEnabled
) {}
