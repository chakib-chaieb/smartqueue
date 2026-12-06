package com.smartqueue.service;

import com.smartqueue.api.ApiException;
import com.smartqueue.api.Dtos.CounterView;
import com.smartqueue.api.Dtos.QueueEntry;
import com.smartqueue.api.Dtos.TicketView;
import com.smartqueue.domain.*;
import com.smartqueue.realtime.RealtimeHub;
import com.smartqueue.repo.CounterRepository;
import com.smartqueue.repo.TicketRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/** Employee side: call the next ticket, start / complete / no-show. */
@Service
public class QueueService {

    private static final Set<TicketStatus> AT_COUNTER = EnumSet.of(TicketStatus.CALLED, TicketStatus.IN_PROGRESS);

    private final CounterRepository counters;
    private final TicketRepository tickets;
    private final TicketService ticketService;
    private final NotificationService notifications;
    private final RealtimeHub hub;

    public QueueService(CounterRepository counters, TicketRepository tickets, TicketService ticketService,
                        NotificationService notifications, RealtimeHub hub) {
        this.counters = counters;
        this.tickets = tickets;
        this.ticketService = ticketService;
        this.notifications = notifications;
        this.hub = hub;
    }

    @Transactional(readOnly = true)
    public CounterView myCounter(Long employeeId) {
        return counterView(counterOf(employeeId));
    }

    @Transactional(readOnly = true)
    public List<QueueEntry> waitingQueue(Long employeeId) {
        Counter c = counterOf(employeeId);
        List<QueueEntry> out = new ArrayList<>();
        int pos = 1;
        for (Ticket t : tickets.findByServiceIdAndStatusOrderById(c.getService().getId(), TicketStatus.WAITING))
            out.add(new QueueEntry(t.getId(), t.getTicketNumber(), pos++, t.getCreatedAt()));
        return out;
    }

    /**
     * Calls the oldest WAITING ticket of the counter's service (FIFO).
     * The counter row is locked, so a counter never has two active tickets; the ticket row is locked
     * with SKIP LOCKED, so two counters never get the same ticket.
     */
    @Transactional
    public TicketView callNext(Long employeeId) {
        Counter c = counters.lockById(counterOf(employeeId).getId()).orElseThrow();
        if (c.getStatus() != CounterStatus.ACTIVE) throw ApiException.conflict("Counter is closed");
        if (!tickets.findByCounterIdAndStatusIn(c.getId(), AT_COUNTER).isEmpty())
            throw ApiException.conflict("Finish the current ticket before calling the next one");

        Long serviceId = c.getService().getId();
        List<Ticket> next = tickets.lockNextWaiting(serviceId, PageRequest.of(0, 1));
        if (next.isEmpty()) throw ApiException.notFound("No waiting ticket");

        Ticket t = next.get(0);
        t.call(c);
        notifications.notify(t, "Le ticket " + t.getTicketNumber() + " est appelé au " + c.getName());
        hub.queueChanged(serviceId);
        ticketService.notifyApproaching(serviceId);
        return ticketService.view(t);
    }

    @Transactional
    public TicketView start(Long employeeId, Long ticketId) {
        Ticket t = atMyCounter(employeeId, ticketId);
        t.start();
        notifications.notify(t, "Votre service a commencé (" + t.getTicketNumber() + ")");
        hub.queueChanged(t.getService().getId());
        return ticketService.view(t);
    }

    @Transactional
    public TicketView complete(Long employeeId, Long ticketId) {
        Ticket t = atMyCounter(employeeId, ticketId);
        t.complete();
        notifications.notify(t, "Ticket " + t.getTicketNumber() + " terminé. Merci !");
        hub.queueChanged(t.getService().getId());
        return ticketService.view(t);
    }

    @Transactional
    public TicketView noShow(Long employeeId, Long ticketId) {
        Ticket t = atMyCounter(employeeId, ticketId);
        t.noShow();
        notifications.notify(t, "Ticket " + t.getTicketNumber() + " marqué absent (NO_SHOW)");
        hub.queueChanged(t.getService().getId());
        return ticketService.view(t);
    }

    // ---- helpers ----

    private Counter counterOf(Long employeeId) {
        return counters.findByEmployeeId(employeeId)
                .orElseThrow(() -> ApiException.notFound("No counter is assigned to you"));
    }

    /** Only the employee of the counter that called the ticket may change it. */
    private Ticket atMyCounter(Long employeeId, Long ticketId) {
        Counter c = counterOf(employeeId);
        Ticket t = tickets.findById(ticketId).orElseThrow(() -> ApiException.notFound("Ticket not found"));
        if (t.getCounter() == null || !t.getCounter().getId().equals(c.getId()))
            throw ApiException.forbidden("This ticket is not handled at your counter");
        return t;
    }

    public CounterView counterView(Counter c) {
        List<Ticket> active = tickets.findByCounterIdAndStatusIn(c.getId(), AT_COUNTER);
        long waiting = tickets.countByServiceIdAndStatus(c.getService().getId(), TicketStatus.WAITING);
        return new CounterView(c.getId(), c.getName(), c.getService().getId(), c.getService().getName(), c.getStatus(),
                c.getEmployee() == null ? null : c.getEmployee().getId(),
                c.getEmployee() == null ? null : c.getEmployee().getFullName(),
                active.isEmpty() ? null : ticketService.view(active.get(0)), waiting);
    }
}
