package com.pgmanagement.common.security;

import org.springframework.core.io.Resource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

/**
 * Reads RSA keys in PEM form. The private key must be PKCS#8 ("BEGIN PRIVATE KEY"), which is what
 * "openssl genpkey" writes. Traditional PKCS#1 ("BEGIN RSA PRIVATE KEY") is rejected.
 */
public final class PemKeys {

    private PemKeys() {
    }

    public static RSAPublicKey readPublicKey(Resource resource) throws IOException, GeneralSecurityException {
        byte[] der = decode(resource, "PUBLIC KEY");
        return (RSAPublicKey) KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(der));
    }

    public static RSAPrivateKey readPrivateKey(Resource resource) throws IOException, GeneralSecurityException {
        byte[] der = decode(resource, "PRIVATE KEY");
        return (RSAPrivateKey) KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(der));
    }

    private static byte[] decode(Resource resource, String label) throws IOException {
        String pem = resource.getContentAsString(StandardCharsets.US_ASCII);
        String body = pem
                .replace("-----BEGIN " + label + "-----", "")
                .replace("-----END " + label + "-----", "")
                .replaceAll("\\s", "");
        return Base64.getDecoder().decode(body);
    }
}
