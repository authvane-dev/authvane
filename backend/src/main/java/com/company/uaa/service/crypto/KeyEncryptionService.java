package com.company.uaa.service.crypto;

public interface KeyEncryptionService {
    public void init();

    public String encrypt(byte[] plaintext, String associatedData);

    public byte[] decrypt(String encrypted, String associatedData);

    public boolean isLegacyFormat(String encrypted);
}
