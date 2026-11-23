package com.company.brehon.service;

public interface SlugValidatorService {
    public boolean isValid(String slug);

    public void validate(String slug);

    public boolean isValidTenantSlug(String slug);

    public void validateTenantSlug(String slug);
}
