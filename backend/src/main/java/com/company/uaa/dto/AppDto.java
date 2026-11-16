package com.company.uaa.dto;

import java.util.UUID;

public record AppDto(
        UUID id,
        String slug,
        String name,
        String description,
        String emailLinkBaseUrl,
        String status
) {}
