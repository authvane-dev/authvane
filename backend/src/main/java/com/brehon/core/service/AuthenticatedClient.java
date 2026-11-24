package com.brehon.core.service;

import com.brehon.core.model.ClientType;
import java.util.UUID;

public record AuthenticatedClient(UUID id, String clientId, ClientType clientType, UUID appId) {}
