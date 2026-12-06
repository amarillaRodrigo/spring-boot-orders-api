package dev.rodrigoamarilla.orders.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;

import dev.rodrigoamarilla.orders.auth.dto.LoginRequest;
import dev.rodrigoamarilla.orders.auth.dto.RegisterRequest;
import dev.rodrigoamarilla.orders.auth.dto.TokenResponse;
import dev.rodrigoamarilla.orders.common.EmailAlreadyUsedException;
import dev.rodrigoamarilla.orders.common.InvalidCredentialsException;
import dev.rodrigoamarilla.orders.common.InvalidRefreshTokenException;
import dev.rodrigoamarilla.orders.security.JwtProperties;
import dev.rodrigoamarilla.orders.security.JwtService;
import dev.rodrigoamarilla.orders.user.Role;
import dev.rodrigoamarilla.orders.user.User;
import dev.rodrigoamarilla.orders.user.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final UserRepository users;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final JwtProperties jwtProperties;

    public AuthService(
            UserRepository users,
            RefreshTokenRepository refreshTokens,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            JwtProperties jwtProperties) {
        this.users = users;
        this.refreshTokens = refreshTokens;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.jwtProperties = jwtProperties;
    }

    @Transactional
    public TokenResponse register(RegisterRequest request) {
        String email = normalize(request.email());
        if (users.existsByEmailIgnoreCase(email)) {
            throw new EmailAlreadyUsedException(email);
        }
        User user = users.save(new User(email, passwordEncoder.encode(request.password()), Role.CUSTOMER));
        return issueTokens(user);
    }

    @Transactional
    public TokenResponse login(LoginRequest request) {
        User user = users.findByEmailIgnoreCase(normalize(request.email()))
                .orElseThrow(InvalidCredentialsException::new);
        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new InvalidCredentialsException();
        }
        return issueTokens(user);
    }

    /**
     * Rotates the refresh token: the presented token is revoked and a new pair is issued. Reusing an
     * old token fails, which limits the damage of a stolen refresh token.
     */
    @Transactional
    public TokenResponse refresh(String rawRefreshToken) {
        RefreshToken stored = refreshTokens.findByTokenHash(sha256(rawRefreshToken))
                .orElseThrow(InvalidRefreshTokenException::new);
        if (!stored.isUsableAt(Instant.now())) {
            throw new InvalidRefreshTokenException();
        }
        stored.revoke();
        return issueTokens(stored.getUser());
    }

    @Transactional
    public void logout(String rawRefreshToken) {
        refreshTokens.findByTokenHash(sha256(rawRefreshToken)).ifPresent(RefreshToken::revoke);
    }

    private TokenResponse issueTokens(User user) {
        String accessToken = jwtService.issueAccessToken(user.getId(), user.getEmail(), user.getRole());
        String rawRefreshToken = newRefreshToken();
        refreshTokens.save(new RefreshToken(
                user,
                sha256(rawRefreshToken),
                Instant.now().plus(jwtProperties.refreshTokenTtl())));
        return new TokenResponse(accessToken, rawRefreshToken, "Bearer", jwtService.accessTokenTtlSeconds());
    }

    private static String newRefreshToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available in this JVM", exception);
        }
    }

    private static String normalize(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
