package com.authvane.core.service;

import com.authvane.core.model.ClientType;
import java.util.UUID;

public record AuthenticatedClient(UUID id, String clientId, ClientType clientType, UUID appId) {}
