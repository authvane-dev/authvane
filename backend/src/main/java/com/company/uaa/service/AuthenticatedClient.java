package com.company.uaa.service;

import com.company.uaa.model.ClientType;
import java.util.UUID;

public record AuthenticatedClient(UUID id, String clientId, ClientType clientType, UUID appId) {}
