package com.authvane.core.service;

import java.util.List;

public interface TurnstileVerifier {

    record VerificationResult(
            boolean success, String action, List<String> errorCodes, boolean transportError) {

        public static VerificationResult of(
                boolean success, String action, List<String> errorCodes) {
            return new VerificationResult(
                    success, action, errorCodes != null ? errorCodes : List.of(), false);
        }

        public static VerificationResult error() {
            return new VerificationResult(false, null, List.of(), true);
        }
    }

    VerificationResult verify(String secretKey, String token, String remoteIp);
}
