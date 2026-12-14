package dev.authvane.core.service;

import java.util.List;

/** Generates, formats, normalizes, and hashes single-use MFA recovery codes. */
public interface RecoveryCodeGenerator {

    /** Generates {@code count} unique Base32 recovery codes formatted in two groups. */
    List<String> generate(int count, int length);

    /** Strips whitespace and separators and uppercases the code for hashing/comparison. */
    String normalize(String rawCode);

    /** Computes the SHA-256 hex digest of a normalized recovery code. */
    String hash(String normalizedCode);
}
