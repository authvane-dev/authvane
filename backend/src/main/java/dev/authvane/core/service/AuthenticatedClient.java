package dev.authvane.core.service;

import dev.authvane.core.model.ClientType;
import java.util.UUID;

public record AuthenticatedClient(UUID id, String clientId, ClientType clientType, UUID appId) {}
