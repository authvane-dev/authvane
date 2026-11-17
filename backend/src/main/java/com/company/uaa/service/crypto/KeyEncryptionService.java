package com.company.uaa.service.crypto;

public interface KeyEncryptionService {
    public void init();

    public String encrypt(byte[] plaintext);

    public byte[] decrypt(String encrypted);
}
