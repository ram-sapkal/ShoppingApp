package com.barcodeshop.security.crypto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = false)
public record EncryptedEnvelope(
        String keyId,
        String iv,
        String ciphertext,
        long timestamp,
        String nonce
) {
}
