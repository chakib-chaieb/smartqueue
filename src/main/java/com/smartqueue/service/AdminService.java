package com.smartqueue.service;

import com.smartqueue.api.ApiException;
import com.smartqueue.api.Dtos.*;
import com.smartqueue.domain.*;
import com.smartqueue.realtime.RealtimeHub;
import com.smartqueue.repo.CounterRepository;
import com.smartqueue.repo.ServiceTypeRepository;
import com.smartqueue.repo.TicketRepository;
import com.smartqueue.repo.UserRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class AdminService {

    private final UserRepository users;
    private final ServiceTypeRepository services;
    private final CounterRepository counters;
    private final TicketRepository tickets;
    private final AuthService auth;
    private final TicketService ticketService;
    private final QueueService queueService;
    private final RealtimeHub hub;

    public AdminService(UserRepository users, ServiceTypeRepository services, CounterRepository counters,
                        TicketRepository tickets, AuthService auth, TicketService ticketService,
                        QueueService queueService, RealtimeHub hub) {
        this.users = users;
        this.services = services;
        this.counters = counters;
        this.tickets = tickets;
        this.auth = auth;
        this.ticketService = ticketService;
        this.queueService = queueService;
        this.hub = hub;
    }

    // ---- users ----
    @Transactional(readOnly = true)
    public List<UserView> users() {
        return users.findAll().stream().map(AuthService::view).toList();
    }

    @Transactional
    public UserView createUser(CreateUserRequest r) {
        return AuthService.view(auth.create(r.fullName(), r.email(), r.password(), r.role()));
    }

    @Transactional
    public UserView setUserActive(Long adminId, Long id, boolean active) {
        if (adminId.equals(id) && !active) throw ApiException.conflict("You cannot deactivate your own account");
        AppUser u = users.findById(id).orElseThrow(() -> ApiException.notFound("User not found"));
        u.setActive(active);
        return AuthService.view(u);
    }

    // ---- services ----
    @Transactional(readOnly = true)
    public List<ServiceView> services() {
        return services.findAll().stream().map(ticketService::serviceView).toList();
    }

    @Transactional
    public ServiceView createService(ServiceRequest r) {
        ServiceType s = new ServiceType(r.name().trim(), r.description());
        if (r.active() != null) s.setActive(r.active());
        return ticketService.serviceView(services.save(s));
    }

    @Transactional
    public ServiceView updateService(Long id, ServiceRequest r) {
        ServiceType s = services.findById(id).orElseThrow(() -> ApiException.notFound("Service not found"));
        s.setName(r.name().trim());
        s.setDescription(r.description());
        if (r.active() != null) s.setActive(r.active());
        hub.queueChanged(id);
        return ticketService.serviceView(s);
    }

    // ---- counters ----
    @Transactional(readOnly = true)
    public List<CounterView> counters() {
        return counters.findAll().stream().map(queueService::counterView).toList();
    }

    @Transactional
    public CounterView createCounter(CounterRequest r) {
        Counter c = new Counter(r.name().trim(), null, null);
        apply(c, r);
        return queueService.counterView(counters.save(c));
    }

    @Transactional
    public CounterView updateCounter(Long id, CounterRequest r) {
        Counter c = counters.findById(id).orElseThrow(() -> ApiException.notFound("Counter not found"));
        c.setName(r.name().trim());
        apply(c, r);
        counters.flush();
        return queueService.counterView(c);
    }

    private void apply(Counter c, CounterRequest r) {
        c.setService(services.findById(r.serviceId()).orElseThrow(() -> ApiException.notFound("Service not found")));
        if (r.status() != null) c.setStatus(r.status());
        if (r.employeeId() == null) {
            c.setEmployee(null);
        } else {
            AppUser e = users.findById(r.employeeId()).orElseThrow(() -> ApiException.notFound("Employee not found"));
            if (e.getRole() != Role.EMPLOYEE) throw ApiException.badRequest("User is not an EMPLOYEE");
            counters.findByEmployeeId(e.getId()).filter(o -> !o.getId().equals(c.getId()))
                    .ifPresent(o -> { throw ApiException.conflict("Employee already assigned to counter " + o.getName()); });
            c.setEmployee(e);
        }
    }

    // ---- supervision / history ----
    @Transactional(readOnly = true)
    public List<TicketView> history(TicketStatus status) {
        PageRequest p = PageRequest.of(0, 200);
        List<Ticket> list = status == null ? tickets.findAllByOrderByIdDesc(p) : tickets.findByStatusOrderByIdDesc(status, p);
        return list.stream().map(ticketService::view).toList();
    }
}
