package com.company.brehon.service;

import com.company.brehon.model.ClientType;
import java.util.UUID;

public record AuthenticatedClient(UUID id, String clientId, ClientType clientType, UUID appId) {}
