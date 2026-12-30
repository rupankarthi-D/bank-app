package com.example.bank.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class JwtServiceTest {

    private static final String SECRET = "test-only-secret-0123456789abcdef0123456789abcdef";

    @Test
    void issuesAndParsesSubjectAndRoleClaims() {
        JwtService jwt = new JwtService(SECRET, 60);
        String token = jwt.issue("alice@mail.com", "CUSTOMER");

        Claims claims = jwt.parse(token);
        assertEquals("alice@mail.com", claims.getSubject());
        assertEquals("CUSTOMER", claims.get("role", String.class));
        assertNotNull(claims.getExpiration());
    }

    @Test
    void rejectsTamperedToken() {
        JwtService jwt = new JwtService(SECRET, 60);
        String token = jwt.issue("admin@bank.local", "ADMIN");
        String tampered = token.substring(0, token.length() - 1)
                + (token.endsWith("X") ? "Y" : "X");

        assertThrows(JwtException.class, () -> jwt.parse(tampered));
    }

    @Test
    void rejectsTokenSignedWithDifferentSecret() {
        JwtService issuer = new JwtService(SECRET, 60);
        JwtService verifier = new JwtService("other-secret-0123456789abcdef0123456789abcdef!!", 60);

        String token = issuer.issue("teller@bank.local", "TELLER");
        assertThrows(JwtException.class, () -> verifier.parse(token));
    }

    @Test
    void rejectsExpiredToken() {
        JwtService jwt = new JwtService(SECRET, -1);
        String expired = jwt.issue("alice@mail.com", "CUSTOMER");

        assertThrows(ExpiredJwtException.class, () -> jwt.parse(expired));
    }
}
