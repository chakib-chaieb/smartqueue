package com.smartqueue.service;

import com.smartqueue.api.ApiException;
import com.smartqueue.api.Dtos.ServiceView;
import com.smartqueue.api.Dtos.TicketView;
import com.smartqueue.domain.*;
import com.smartqueue.realtime.RealtimeHub;
import com.smartqueue.repo.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

@Service
public class TicketService {

    public static final Set<TicketStatus> ACTIVE = EnumSet.of(TicketStatus.WAITING, TicketStatus.CALLED, TicketStatus.IN_PROGRESS);
    private static final String SEQ = "TICKET";

    private final TicketRepository tickets;
    private final ServiceTypeRepository services;
    private final UserRepository users;
    private final TicketSequenceRepository sequences;
    private final RealtimeHub hub;
    private final QueueMetrics metrics;
    private final NotificationService notifications;

    public TicketService(TicketRepository tickets, ServiceTypeRepository services, UserRepository users,
                         TicketSequenceRepository sequences, RealtimeHub hub, QueueMetrics metrics,
                         NotificationService notifications) {
        this.tickets = tickets;
        this.services = services;
        this.users = users;
        this.sequences = sequences;
        this.hub = hub;
        this.metrics = metrics;
        this.notifications = notifications;
    }

    @Transactional(readOnly = true)
    public List<ServiceView> activeServices() {
        return services.findByActiveTrueOrderByName().stream().map(this::serviceView).toList();
    }

    public ServiceView serviceView(ServiceType s) {
        long waiting = tickets.countByServiceIdAndStatus(s.getId(), TicketStatus.WAITING);
        return new ServiceView(s.getId(), s.getName(), s.getDescription(), s.isActive(), waiting,
                (int) Math.ceil(waiting * metrics.avgProcessingMinutes(s.getId())));
    }

    /**
     * Creates a ticket. The sequence row is locked (SELECT ... FOR UPDATE) until commit, so concurrent
     * requests get distinct, gapless numbers; the unique constraint is a second safety net.
     */
    @Transactional
    public TicketView create(Long userId, Long serviceId) {
        ServiceType s = services.findById(serviceId).orElseThrow(() -> ApiException.notFound("Service not found"));
        if (!s.isActive()) throw ApiException.conflict("This service is currently disabled");
        if (tickets.existsByUserIdAndServiceIdAndStatusIn(userId, serviceId, ACTIVE))
            throw ApiException.conflict("You already have an active ticket for this service");

        AppUser u = users.getReferenceById(userId);
        TicketSequence seq = sequences.lockByName(SEQ)
                .orElseThrow(() -> new IllegalStateException("Ticket sequence not initialised"));
        Ticket t = tickets.save(new Ticket(String.format("SQ-%03d", seq.next()), u, s));

        hub.queueChanged(serviceId);
        return view(t);
    }

    @Transactional(readOnly = true)
    public List<TicketView> mine(Long userId) {
        return tickets.findByUserIdOrderByIdDesc(userId).stream().map(this::view).toList();
    }

    /** A client can only read his own tickets. */
    @Transactional(readOnly = true)
    public TicketView get(Long userId, Long ticketId) {
        return view(owned(userId, ticketId));
    }

    /** Cancellation policy: only while WAITING (not once called). */
    @Transactional
    public TicketView cancel(Long userId, Long ticketId) {
        Ticket t = owned(userId, ticketId);
        t.cancel();
        Long sid = t.getService().getId();
        hub.queueChanged(sid);
        hub.ticketChanged(userId, t.getId(), t.getStatus().name(), "Ticket " + t.getTicketNumber() + " annulé");
        notifyApproaching(sid);
        return view(t);
    }

    /** Sends "your turn is near" once to the first waiting tickets of a service. */
    @Transactional
    public void notifyApproaching(Long serviceId) {
        List<Ticket> waiting = tickets.findByServiceIdAndStatusOrderById(serviceId, TicketStatus.WAITING);
        for (int i = 0; i < Math.min(2, waiting.size()); i++) {
            Ticket w = waiting.get(i);
            if (!w.isNearNotified()) {
                w.setNearNotified(true);
                notifications.notify(w, "Votre tour approche : position " + (i + 1) + " pour le ticket " + w.getTicketNumber());
            }
        }
    }

    public TicketView view(Ticket t) {
        Integer position = null;
        Integer estimate = null;
        if (t.getStatus() == TicketStatus.WAITING) {
            long ahead = tickets.countWaitingAhead(t.getService().getId(), t.getId());
            position = (int) ahead + 1;
            estimate = (int) Math.ceil(ahead * metrics.avgProcessingMinutes(t.getService().getId()));
        }
        return new TicketView(t.getId(), t.getTicketNumber(), t.getService().getId(), t.getService().getName(),
                t.getStatus(), position, estimate,
                t.getCounter() == null ? null : t.getCounter().getName(),
                t.getCreatedAt(), t.getCalledAt(), t.getCompletedAt());
    }

    private Ticket owned(Long userId, Long ticketId) {
        Ticket t = tickets.findById(ticketId).orElseThrow(() -> ApiException.notFound("Ticket not found"));
        if (!t.getUser().getId().equals(userId)) throw ApiException.forbidden("This ticket belongs to another user");
        return t;
    }
}
