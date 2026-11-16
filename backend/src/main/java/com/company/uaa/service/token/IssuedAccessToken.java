package com.company.uaa.service.token;

public record IssuedAccessToken(String tokenValue, long expiresInSeconds) {
}
