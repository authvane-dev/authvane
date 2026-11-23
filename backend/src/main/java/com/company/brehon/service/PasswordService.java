package com.company.brehon.service;

public interface PasswordService {
    public String hash(String rawPassword);

    public boolean matches(String rawPassword, String hash);

    public boolean matchesOrDummy(String rawPassword, String hashOrNull);
}
