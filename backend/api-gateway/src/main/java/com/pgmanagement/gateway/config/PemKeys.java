package com.pgmanagement.gateway.config;

import org.springframework.core.io.Resource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

/** Reads an RSA public key in PEM ("-----BEGIN PUBLIC KEY-----") form. */
final class PemKeys {

    private PemKeys() {
    }

    static RSAPublicKey readRsaPublicKey(Resource resource) throws IOException, GeneralSecurityException {
        String pem = resource.getContentAsString(StandardCharsets.US_ASCII);
        String base64 = pem
                .replace("-----BEGIN PUBLIC KEY-----", "")
                .replace("-----END PUBLIC KEY-----", "")
                .replaceAll("\\s", "");
        byte[] der = Base64.getDecoder().decode(base64);
        return (RSAPublicKey) KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(der));
    }
}
