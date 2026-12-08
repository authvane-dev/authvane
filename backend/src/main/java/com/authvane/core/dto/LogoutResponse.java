package com.authvane.core.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "App logout response with optional federated provider logout URL")
public record LogoutResponse(String providerLogoutUrl) {}
