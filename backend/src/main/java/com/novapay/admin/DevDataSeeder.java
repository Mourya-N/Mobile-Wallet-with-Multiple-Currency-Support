package com.novapay.admin;

import com.novapay.users.entity.Role;
import com.novapay.users.entity.User;
import com.novapay.users.repository.RoleRepository;
import com.novapay.users.repository.UserRepository;
import com.novapay.wallets.service.WalletService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Seeds development-only demo accounts when running under the 'dev' profile.
 */
@Component
@Profile("dev")
public class DevDataSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DevDataSeeder.class);

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final WalletService walletService;

    public DevDataSeeder(
            UserRepository userRepository,
            RoleRepository roleRepository,
            PasswordEncoder passwordEncoder,
            WalletService walletService) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.passwordEncoder = passwordEncoder;
        this.walletService = walletService;
    }

    @Override
    @Transactional
    public void run(String... args) {
        Role userRole = roleRepository.findByName("ROLE_USER").orElse(null);
        Role adminRole = roleRepository.findByName("ROLE_ADMIN").orElse(null);
        if (userRole == null || adminRole == null) return;

        if (!userRepository.existsByEmailIgnoreCase("admin@novapay.dev")) {
            User admin = new User();
            admin.setEmail("admin@novapay.dev");
            admin.setPasswordHash(passwordEncoder.encode("Admin123!@#"));
            admin.setFullName("NOVAPAY Operations Admin");
            admin.setPreferredCurrency("USD");
            admin.setEmailVerified(true);
            admin.setStatus("ACTIVE");
            admin.getRoles().add(userRole);
            admin.getRoles().add(adminRole);
            userRepository.save(admin);
            walletService.getOrCreateWalletEntity(admin.getId(), "USD");
            log.info("Seeded dev admin account: admin@novapay.dev");
        }

        if (!userRepository.existsByEmailIgnoreCase("alex@novapay.dev")) {
            User demo = new User();
            demo.setEmail("alex@novapay.dev");
            demo.setPasswordHash(passwordEncoder.encode("User123!@#"));
            demo.setFullName("Alex Mercer");
            demo.setPreferredCurrency("USD");
            demo.setEmailVerified(true);
            demo.setStatus("ACTIVE");
            demo.getRoles().add(userRole);
            userRepository.save(demo);
            walletService.getOrCreateWalletEntity(demo.getId(), "USD");
            walletService.getOrCreateWalletEntity(demo.getId(), "EUR");
            log.info("Seeded dev user account: alex@novapay.dev");
        }
    }
}
