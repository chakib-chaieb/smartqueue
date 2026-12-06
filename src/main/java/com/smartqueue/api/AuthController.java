package com.smartqueue.api;

import com.smartqueue.api.Dtos.*;
import com.smartqueue.repo.UserRepository;
import com.smartqueue.security.CurrentUser;
import com.smartqueue.service.AuthService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService auth;
    private final UserRepository users;

    public AuthController(AuthService auth, UserRepository users) {
        this.auth = auth;
        this.users = users;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthResponse register(@Valid @RequestBody RegisterRequest r) {
        return auth.register(r);
    }

    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest r) {
        return auth.login(r);
    }

    @GetMapping("/me")
    public UserView me(@AuthenticationPrincipal CurrentUser me) {
        if (me == null) throw ApiException.unauthorized("Authentication required");
        return users.findById(me.id()).map(AuthService::view)
                .orElseThrow(() -> ApiException.unauthorized("Unknown user"));
    }
}
