
package com.pdms.auth.bootstrap;

import com.pdms.user.entity.Role;
import com.pdms.user.entity.User;
import com.pdms.user.repository.UserRepository;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
@Profile("local & !prod & !test")
public class BootstrapAdminInitializer implements ApplicationRunner {
    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(BootstrapAdminInitializer.class);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${app.bootstrap-admin.email:}")
    private String adminEmail;

    @Value("${app.bootstrap-admin.password:}")
    private String adminPassword;

    public BootstrapAdminInitializer(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(ApplicationArguments args) {

        if (adminEmail.isBlank() && adminPassword.isBlank()) {
            log.info(
                    "Bootstrap admin credentials not configured. Skipping."
            );
            return;
        }

        if (adminEmail.isBlank() || adminPassword.isBlank()) {
            throw new IllegalStateException(
                    "Both bootstrap admin email and password are required"
            );
        }

        if (adminPassword.length() < 12) {
            throw new IllegalStateException(
                    "Bootstrap admin password must contain at least 12 characters"
            );
        }

        if (userRepository.existsByRole(Role.TPO_ADMIN)) {
            log.info("TPO Admin already exists. Skipping bootstrap.");
            return;
        }

        if (userRepository.existsByEmailIgnoreCase(adminEmail.trim())) {
            throw new IllegalStateException(
                    "Bootstrap email already belongs to another account"
            );
        }

        String encodedPassword = passwordEncoder.encode(adminPassword);

        User admin = User.createBootstrapAdmin(
                adminEmail,
                encodedPassword
        );

        userRepository.save(admin);

        log.info("Initial TPO Admin created successfully.");
    }
}
