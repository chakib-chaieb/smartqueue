package com.smartqueue.config;

import com.smartqueue.domain.Role;
import com.smartqueue.domain.TicketSequence;
import com.smartqueue.repo.TicketSequenceRepository;
import com.smartqueue.repo.UserRepository;
import com.smartqueue.service.AuthService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/** Seeds the ticket sequence row and (optionally) the first admin from environment variables. */
@Component
public class DataInitializer implements ApplicationRunner {

    private final TicketSequenceRepository sequences;
    private final UserRepository users;
    private final AuthService auth;
    private final String adminEmail;
    private final String adminPassword;

    public DataInitializer(TicketSequenceRepository sequences, UserRepository users, AuthService auth,
                           @Value("${smartqueue.admin.email}") String adminEmail,
                           @Value("${smartqueue.admin.password:}") String adminPassword) {
        this.sequences = sequences;
        this.users = users;
        this.auth = auth;
        this.adminEmail = adminEmail;
        this.adminPassword = adminPassword;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!sequences.existsById("TICKET")) sequences.save(new TicketSequence("TICKET"));

        if (!adminPassword.isBlank() && !users.existsByEmail(adminEmail.toLowerCase())) {
            auth.create("Administrator", adminEmail, adminPassword, Role.ADMIN);
            System.out.println("[SmartQueue] Admin account created: " + adminEmail);
        } else if (adminPassword.isBlank() && users.count() == 0) {
            System.out.println("[SmartQueue] No user exists. Set SMARTQUEUE_ADMIN_PASSWORD to create the first admin.");
        }
    }
}
