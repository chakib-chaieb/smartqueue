package com.smartqueue.service;

import com.smartqueue.api.ApiException;
import com.smartqueue.api.Dtos.*;
import com.smartqueue.domain.AppUser;
import com.smartqueue.domain.Role;
import com.smartqueue.repo.UserRepository;
import com.smartqueue.security.JwtService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final JwtService jwt;

    public AuthService(UserRepository users, PasswordEncoder encoder, JwtService jwt) {
        this.users = users;
        this.encoder = encoder;
        this.jwt = jwt;
    }

    /** Public registration always creates a CLIENT. */
    @Transactional
    public AuthResponse register(RegisterRequest r) {
        AppUser u = create(r.fullName(), r.email(), r.password(), Role.CLIENT);
        return new AuthResponse(jwt.issue(u), view(u));
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest r) {
        AppUser u = users.findByEmail(r.email().trim().toLowerCase()).orElse(null);
        // same message for unknown email / wrong password / disabled account
        if (u == null || !u.isActive() || !encoder.matches(r.password(), u.getPassword()))
            throw ApiException.unauthorized("Invalid credentials");
        return new AuthResponse(jwt.issue(u), view(u));
    }

    /** Used by register and by admins (employee / admin accounts). */
    @Transactional
    public AppUser create(String fullName, String email, String password, Role role) {
        String e = email.trim().toLowerCase();
        if (users.existsByEmail(e)) throw ApiException.conflict("Email already registered");
        return users.save(new AppUser(fullName.trim(), e, encoder.encode(password), role));
    }

    public static UserView view(AppUser u) {
        return new UserView(u.getId(), u.getFullName(), u.getEmail(), u.getRole(), u.isActive());
    }
}
