package com.smartqueue.api;

import com.smartqueue.api.Dtos.*;
import com.smartqueue.security.CurrentUser;
import com.smartqueue.service.NotificationService;
import com.smartqueue.service.TicketService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Client endpoints (role CLIENT) + shared read endpoints (any authenticated user). */
@RestController
@RequestMapping("/api")
public class TicketController {

    private final TicketService tickets;
    private final NotificationService notifications;

    public TicketController(TicketService tickets, NotificationService notifications) {
        this.tickets = tickets;
        this.notifications = notifications;
    }

    @GetMapping("/services")
    public List<ServiceView> services() {
        return tickets.activeServices();
    }

    @PostMapping("/tickets")
    @ResponseStatus(HttpStatus.CREATED)
    public TicketView create(@Valid @RequestBody CreateTicketRequest r, @AuthenticationPrincipal CurrentUser me) {
        return tickets.create(me.id(), r.serviceId());
    }

    @GetMapping("/tickets/me")
    public List<TicketView> mine(@AuthenticationPrincipal CurrentUser me) {
        return tickets.mine(me.id());
    }

    @GetMapping("/tickets/{id}")
    public TicketView get(@PathVariable Long id, @AuthenticationPrincipal CurrentUser me) {
        return tickets.get(me.id(), id);
    }

    @PostMapping("/tickets/{id}/cancel")
    public TicketView cancel(@PathVariable Long id, @AuthenticationPrincipal CurrentUser me) {
        return tickets.cancel(me.id(), id);
    }

    @GetMapping("/notifications")
    public List<NotificationView> notifications(@AuthenticationPrincipal CurrentUser me) {
        return notifications.mine(me.id());
    }

    @PostMapping("/notifications/{id}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void read(@PathVariable Long id, @AuthenticationPrincipal CurrentUser me) {
        notifications.markRead(me.id(), id);
    }
}
