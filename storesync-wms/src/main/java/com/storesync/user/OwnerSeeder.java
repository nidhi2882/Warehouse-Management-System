package com.storesync.user;

import com.storesync.common.audit.AuditService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Component
@RequiredArgsConstructor
public class OwnerSeeder implements CommandLineRunner {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;

    @Value("${app.seed.owner-name:StoreSync Owner}")
    private String ownerName;

    @Value("${app.seed.owner-email:owner@storesync.local}")
    private String ownerEmail;

    @Value("${app.seed.owner-password:Owner@12345}")
    private String ownerPassword;

    @Override
    @Transactional
    public void run(String... args) {
        if (userRepository.existsByRole(Role.OWNER) || userRepository.existsByEmailIgnoreCase(ownerEmail)) {
            return;
        }
        String hash = passwordEncoder.encode(ownerPassword);
        User owner = new User(ownerName, ownerEmail.toLowerCase(), hash, Role.OWNER, null);
        User saved = userRepository.save(owner);
        auditService.log(saved.getId(), "SEED_OWNER", "USER", saved.getId(), "Seeded initial OWNER user");
        log.info("Seeded initial OWNER user with email={}", saved.getEmail());
    }
}
