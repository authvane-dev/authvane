package com.brehon.core.service;

public record IssuedAccessToken(String tokenValue, long expiresInSeconds) {}
