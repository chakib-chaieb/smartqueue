package com.smartqueue.security;

import com.smartqueue.domain.Role;

/** Authenticated principal placed in the security context by JwtAuthFilter. */
public record CurrentUser(Long id, String email, Role role) {
}
