package com.smartqueue.api;

import com.smartqueue.api.Dtos.*;
import com.smartqueue.domain.TicketStatus;
import com.smartqueue.security.CurrentUser;
import com.smartqueue.service.AdminService;
import com.smartqueue.service.StatsService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Administrator endpoints (role ADMIN, enforced in SecurityConfig). */
@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final AdminService admin;
    private final StatsService stats;

    public AdminController(AdminService admin, StatsService stats) {
        this.admin = admin;
        this.stats = stats;
    }

    @GetMapping("/users")
    public List<UserView> users() {
        return admin.users();
    }

    @PostMapping("/users")
    @ResponseStatus(HttpStatus.CREATED)
    public UserView createUser(@Valid @RequestBody CreateUserRequest r) {
        return admin.createUser(r);
    }

    @PutMapping("/users/{id}/active")
    public UserView setActive(@PathVariable Long id, @RequestBody ActiveRequest r, @AuthenticationPrincipal CurrentUser me) {
        return admin.setUserActive(me.id(), id, r.active());
    }

    @GetMapping("/services")
    public List<ServiceView> services() {
        return admin.services();
    }

    @PostMapping("/services")
    @ResponseStatus(HttpStatus.CREATED)
    public ServiceView createService(@Valid @RequestBody ServiceRequest r) {
        return admin.createService(r);
    }

    @PutMapping("/services/{id}")
    public ServiceView updateService(@PathVariable Long id, @Valid @RequestBody ServiceRequest r) {
        return admin.updateService(id, r);
    }

    @GetMapping("/counters")
    public List<CounterView> counters() {
        return admin.counters();
    }

    @PostMapping("/counters")
    @ResponseStatus(HttpStatus.CREATED)
    public CounterView createCounter(@Valid @RequestBody CounterRequest r) {
        return admin.createCounter(r);
    }

    @PutMapping("/counters/{id}")
    public CounterView updateCounter(@PathVariable Long id, @Valid @RequestBody CounterRequest r) {
        return admin.updateCounter(id, r);
    }

    @GetMapping("/tickets")
    public List<TicketView> history(@RequestParam(required = false) TicketStatus status) {
        return admin.history(status);
    }

    @GetMapping("/stats")
    public Stats stats() {
        return stats.global();
    }
}
