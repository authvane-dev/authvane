package com.brehon.core.service;

public interface SecureTokenService {
    public String generate256BitToken();

    public String sha256Hex(String value);
}
