package com.company.uaa.service;

import com.company.uaa.dto.TenantDto;
import com.company.uaa.repository.TenantRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@Transactional
public class TenantManagerService {

    private final TenantRepository tenantRepository;

    public TenantManagerService(TenantRepository tenantRepository) {
        this.tenantRepository = tenantRepository;
    }

    public List<TenantDto> listTenants(UUID appId) {
        return tenantRepository.findByAppId(appId).stream()
                .map(tenant -> new TenantDto(
                        tenant.getId(),
                        tenant.getAppId(),
                        tenant.getSlug(),
                        tenant.getName(),
                        tenant.getStatus(),
                        tenant.isSelfRegistrationEnabled()
                ))
                .toList();
    }
}
