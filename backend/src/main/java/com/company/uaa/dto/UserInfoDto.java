package com.company.uaa.dto;

import java.util.List;
import java.util.UUID;

public record UserInfoDto(
        UUID id,
        String email,
        String firstName,
        String lastName,
        List<String> roles,
        UUID tenantId,
        UUID appId
) {}
