package dev.rodrigoamarilla.orders.security;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import dev.rodrigoamarilla.orders.user.Role;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import static org.assertj.core.api.Assertions.assertThat;

class JwtServiceTest {

    private static final String SECRET = "0123456789012345678901234567890123456789";

    private final SecretKey key = new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    private final JwtProperties properties = new JwtProperties(SECRET, "orders-api", Duration.ofMinutes(15), Duration.ofDays(7));
    private final JwtEncoder encoder = new NimbusJwtEncoder(new ImmutableSecret<>(key));
    private final JwtDecoder decoder = NimbusJwtDecoder.withSecretKey(key)
            .macAlgorithm(MacAlgorithm.HS256)
            .build();

    @Test
    void issuesATokenWithSubjectRolesAndExpiry() {
        JwtService jwtService = new JwtService(encoder, properties);
        UUID userId = UUID.randomUUID();

        String token = jwtService.issueAccessToken(userId, "ana@example.com", Role.ADMIN);
        Jwt jwt = decoder.decode(token);

        assertThat(jwt.getSubject()).isEqualTo(userId.toString());
        assertThat(jwt.getClaimAsString("iss")).isEqualTo("orders-api");
        assertThat(jwt.getClaimAsString("email")).isEqualTo("ana@example.com");
        assertThat(jwt.getClaimAsStringList("roles")).containsExactly("ADMIN");
        assertThat(jwt.getExpiresAt()).isAfter(jwt.getIssuedAt());
    }

    @Test
    void exposesTheAccessTokenTtlInSeconds() {
        JwtService jwtService = new JwtService(encoder, properties);

        assertThat(jwtService.accessTokenTtlSeconds()).isEqualTo(900);
    }

    @Test
    void rejectsASecretShorterThan32Bytes() {
        assertThat(org.assertj.core.api.Assertions.catchThrowable(() ->
                new JwtProperties("too-short", "orders-api", Duration.ofMinutes(15), Duration.ofDays(7))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("at least 32 bytes");
    }
}
