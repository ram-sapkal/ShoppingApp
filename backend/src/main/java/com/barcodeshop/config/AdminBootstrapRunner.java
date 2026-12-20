package com.barcodeshop.config;

import com.barcodeshop.domain.entity.User;
import com.barcodeshop.domain.enums.Role;
import com.barcodeshop.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Seeds the initial ADMIN user strictly from environment variables (never hardcoded credentials).
 */
@Component
public class AdminBootstrapRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrapRunner.class);

    private final AppSecurityProperties properties;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public AdminBootstrapRunner(AppSecurityProperties properties,
                                UserRepository userRepository,
                                PasswordEncoder passwordEncoder) {
        this.properties = properties;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        AppSecurityProperties.BootstrapAdmin cfg = properties.getBootstrapAdmin();
        if (cfg.getEmail() == null || cfg.getEmail().isBlank()
                || cfg.getPassword() == null || cfg.getPassword().isBlank()) {
            return;
        }
        String email = cfg.getEmail().trim().toLowerCase();
        if (userRepository.existsByEmailIgnoreCase(email)) {
            return;
        }
        if (cfg.getPassword().length() < 12) {
            throw new IllegalStateException("APP_BOOTSTRAP_ADMIN_PASSWORD must be at least 12 characters long.");
        }
        User admin = new User();
        admin.setFullName(cfg.getName() == null || cfg.getName().isBlank() ? "Store Admin" : cfg.getName().trim());
        admin.setEmail(email);
        admin.setPasswordHash(passwordEncoder.encode(cfg.getPassword()));
        admin.setRole(Role.ADMIN);
        admin.setActive(true);
        userRepository.save(admin);
        log.info("Bootstrapped initial ADMIN account. Remove APP_BOOTSTRAP_ADMIN_* env vars after initial setup.");
    }
}
