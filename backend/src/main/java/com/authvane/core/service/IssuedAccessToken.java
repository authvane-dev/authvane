package com.authvane.core.service;

public record IssuedAccessToken(String tokenValue, long expiresInSeconds) {}
