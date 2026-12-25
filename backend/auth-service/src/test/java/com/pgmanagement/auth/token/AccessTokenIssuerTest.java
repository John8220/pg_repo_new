package com.pgmanagement.auth.token;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.pgmanagement.auth.domain.Role;
import com.pgmanagement.auth.domain.UserAccount;
import com.pgmanagement.auth.support.TestKeys;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class AccessTokenIssuerTest {

    @Test
    void issuesAVerifiableRs256TokenWithSubjectRolesAndIssuer() throws Exception {
        AccessTokenIssuer issuer = new AccessTokenIssuer(TestKeys.privateKey(), TestKeys.authProperties());
        UserAccount user = new UserAccount("alice@example.com", "unused-hash", List.of(Role.ADMIN, Role.MANAGER));
        ReflectionTestUtils.setField(user, "id", "u-42");

        SignedJWT jwt = SignedJWT.parse(issuer.issue(user));

        assertThat(jwt.verify(new RSASSAVerifier(TestKeys.publicKey()))).isTrue();
        assertThat(jwt.getHeader().getAlgorithm()).isEqualTo(JWSAlgorithm.RS256);

        JWTClaimsSet claims = jwt.getJWTClaimsSet();
        assertThat(claims.getSubject()).isEqualTo("u-42");
        assertThat(claims.getIssuer()).isEqualTo(TestKeys.ISSUER);
        assertThat(claims.getStringListClaim("roles")).containsExactly("ADMIN", "MANAGER");
        assertThat(claims.getStringClaim("email")).isEqualTo("alice@example.com");
        assertThat(claims.getExpirationTime().toInstant())
                .isAfter(Instant.now().plusSeconds(800))
                .isBefore(Instant.now().plusSeconds(1000));
    }

    @Test
    void eachTokenHasItsOwnId() {
        AccessTokenIssuer issuer = new AccessTokenIssuer(TestKeys.privateKey(), TestKeys.authProperties());
        UserAccount user = new UserAccount("alice@example.com", "unused-hash", List.of(Role.RESIDENT));
        ReflectionTestUtils.setField(user, "id", "u-1");

        assertThat(issuer.issue(user)).isNotEqualTo(issuer.issue(user));
    }
}
