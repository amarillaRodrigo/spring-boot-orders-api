package dev.rodrigoamarilla.orders.auth;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    private static final JwtProperties PROPERTIES = new JwtProperties(
            "0123456789012345678901234567890123456789",
            "orders-api",
            Duration.ofMinutes(15),
            Duration.ofDays(7));

    @Mock
    private UserRepository users;

    @Mock
    private RefreshTokenRepository refreshTokens;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private JwtService jwtService;

    private AuthService authService;

    @BeforeEach
    void setUp() {
        authService = new AuthService(users, refreshTokens, passwordEncoder, jwtService, PROPERTIES);
    }

    @Test
    void registerNormalisesTheEmailAndStoresThePasswordHashed() {
        when(users.existsByEmailIgnoreCase("ana@example.com")).thenReturn(false);
        when(passwordEncoder.encode("strong-password")).thenReturn("bcrypt-hash");
        when(users.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(jwtService.issueAccessToken(any(), anyString(), any())).thenReturn("access-token");
        when(jwtService.accessTokenTtlSeconds()).thenReturn(900L);

        TokenResponse response = authService.register(new RegisterRequest("  Ana@Example.COM  ", "strong-password"));

        assertThat(response.accessToken()).isEqualTo("access-token");
        assertThat(response.tokenType()).isEqualTo("Bearer");
        assertThat(response.refreshToken()).isNotBlank();
        assertThat(response.expiresIn()).isEqualTo(900L);
        verify(users).save(argThat(user ->
                "ana@example.com".equals(user.getEmail())
                        && "bcrypt-hash".equals(user.getPasswordHash())
                        && user.getRole() == Role.CUSTOMER));
        verify(refreshTokens).save(any(RefreshToken.class));
    }

    @Test
    void registerRejectsAnEmailThatIsAlreadyInUse() {
        when(users.existsByEmailIgnoreCase("ana@example.com")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(new RegisterRequest("ana@example.com", "strong-password")))
                .isInstanceOf(EmailAlreadyUsedException.class);

        verify(users, never()).save(any());
    }

    @Test
    void loginRejectsAWrongPasswordWithoutRevealingWhy() {
        User user = new User("ana@example.com", "bcrypt-hash", Role.CUSTOMER);
        when(users.findByEmailIgnoreCase("ana@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("wrong-password", "bcrypt-hash")).thenReturn(false);

        assertThatThrownBy(() -> authService.login(new LoginRequest("ana@example.com", "wrong-password")))
                .isInstanceOf(InvalidCredentialsException.class);
    }

    @Test
    void loginRejectsAnUnknownEmailWithTheSameError() {
        when(users.findByEmailIgnoreCase("nobody@example.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.login(new LoginRequest("nobody@example.com", "whatever")))
                .isInstanceOf(InvalidCredentialsException.class);
    }

    @Test
    void refreshRotatesTheTokenAndRevokesTheOldOne() {
        String rawToken = "raw-refresh-token";
        User user = new User("ana@example.com", "bcrypt-hash", Role.CUSTOMER);
        RefreshToken stored = new RefreshToken(user, AuthService.sha256(rawToken), Instant.now().plusSeconds(3600));

        when(refreshTokens.findByTokenHash(AuthService.sha256(rawToken))).thenReturn(Optional.of(stored));
        when(jwtService.issueAccessToken(any(), anyString(), any())).thenReturn("new-access-token");
        when(jwtService.accessTokenTtlSeconds()).thenReturn(900L);

        TokenResponse response = authService.refresh(rawToken);

        assertThat(response.accessToken()).isEqualTo("new-access-token");
        assertThat(stored.isRevoked()).isTrue();
        verify(refreshTokens).save(any(RefreshToken.class));
    }

    @Test
    void refreshRejectsATokenThatWasAlreadyUsed() {
        String rawToken = "used-token";
        User user = new User("ana@example.com", "bcrypt-hash", Role.CUSTOMER);
        RefreshToken stored = new RefreshToken(user, AuthService.sha256(rawToken), Instant.now().plusSeconds(3600));
        stored.revoke();

        when(refreshTokens.findByTokenHash(AuthService.sha256(rawToken))).thenReturn(Optional.of(stored));

        assertThatThrownBy(() -> authService.refresh(rawToken))
                .isInstanceOf(InvalidRefreshTokenException.class);
    }

    @Test
    void refreshRejectsAnExpiredToken() {
        String rawToken = "expired-token";
        User user = new User("ana@example.com", "bcrypt-hash", Role.CUSTOMER);
        RefreshToken stored = new RefreshToken(user, AuthService.sha256(rawToken), Instant.now().minusSeconds(1));

        when(refreshTokens.findByTokenHash(AuthService.sha256(rawToken))).thenReturn(Optional.of(stored));

        assertThatThrownBy(() -> authService.refresh(rawToken))
                .isInstanceOf(InvalidRefreshTokenException.class);
    }
}
