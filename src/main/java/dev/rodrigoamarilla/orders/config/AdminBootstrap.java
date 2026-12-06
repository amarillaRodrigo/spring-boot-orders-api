package dev.rodrigoamarilla.orders.config;

import java.util.Locale;

import dev.rodrigoamarilla.orders.user.Role;
import dev.rodrigoamarilla.orders.user.User;
import dev.rodrigoamarilla.orders.user.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/**
 * Creates the first admin account when APP_ADMIN_EMAIL and APP_ADMIN_PASSWORD are set. There is no
 * public endpoint that can grant ADMIN, so a fresh deployment needs this bootstrap or manual SQL.
 */
@Component
public class AdminBootstrap {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final String email;
    private final String password;

    public AdminBootstrap(
            UserRepository users,
            PasswordEncoder passwordEncoder,
            @Value("${app.admin.email:}") String email,
            @Value("${app.admin.password:}") String password) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.email = email;
        this.password = password;
    }

    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void createAdminIfConfigured() {
        if (!StringUtils.hasText(email) || !StringUtils.hasText(password)) {
            return;
        }
        if (password.length() < 10 || password.length() > 72) {
            throw new IllegalStateException("app.admin.password must be between 10 and 72 characters");
        }
        String normalized = email.trim().toLowerCase(Locale.ROOT);
        if (users.existsByEmailIgnoreCase(normalized)) {
            return;
        }
        users.save(new User(normalized, passwordEncoder.encode(password), Role.ADMIN));
        log.info("Bootstrap admin account created for {}", normalized);
    }
}
