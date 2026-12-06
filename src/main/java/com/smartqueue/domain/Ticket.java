package com.smartqueue.domain;

import jakarta.persistence.*;

import java.time.Instant;

@Entity
@Table(name = "tickets", indexes = {
        @Index(name = "idx_ticket_service_status", columnList = "service_id,status"),
        @Index(name = "idx_ticket_user", columnList = "user_id")})
public class Ticket {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Human readable unique number, e.g. SQ-025. Unique constraint guards against collisions. */
    @Column(name = "ticket_number", nullable = false, unique = true, length = 20)
    private String ticketNumber;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private AppUser user;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "service_id")
    private ServiceType service;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "counter_id")
    private Counter counter;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TicketStatus status = TicketStatus.WAITING;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "called_at")
    private Instant calledAt;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    /** True once the "your turn is near" notification was sent. */
    @Column(name = "near_notified", nullable = false)
    private boolean nearNotified = false;

    @Version
    private long version;

    protected Ticket() {
    }

    public Ticket(String ticketNumber, AppUser user, ServiceType service) {
        this.ticketNumber = ticketNumber;
        this.user = user;
        this.service = service;
    }

    // ---- state machine: WAITING -> CALLED -> IN_PROGRESS -> COMPLETED (+ CANCELLED, NO_SHOW) ----

    public void call(Counter c) {
        require(TicketStatus.WAITING, "Only a WAITING ticket can be called");
        this.status = TicketStatus.CALLED;
        this.counter = c;
        this.calledAt = Instant.now();
    }

    public void start() {
        require(TicketStatus.CALLED, "Only a CALLED ticket can be started");
        this.status = TicketStatus.IN_PROGRESS;
        this.startedAt = Instant.now();
    }

    public void complete() {
        require(TicketStatus.IN_PROGRESS, "Only an IN_PROGRESS ticket can be completed");
        this.status = TicketStatus.COMPLETED;
        this.completedAt = Instant.now();
    }

    public void noShow() {
        require(TicketStatus.CALLED, "Only a CALLED ticket can be marked NO_SHOW");
        this.status = TicketStatus.NO_SHOW;
        this.completedAt = Instant.now();
    }

    public void cancel() {
        require(TicketStatus.WAITING, "Only a WAITING ticket can be cancelled");
        this.status = TicketStatus.CANCELLED;
        this.completedAt = Instant.now();
    }

    private void require(TicketStatus expected, String message) {
        if (status != expected) throw new IllegalStateException(message + " (current: " + status + ")");
    }

    public Long getId() { return id; }
    public String getTicketNumber() { return ticketNumber; }
    public AppUser getUser() { return user; }
    public ServiceType getService() { return service; }
    public Counter getCounter() { return counter; }
    public TicketStatus getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getCalledAt() { return calledAt; }
    public Instant getStartedAt() { return startedAt; }
    public Instant getCompletedAt() { return completedAt; }
    public boolean isNearNotified() { return nearNotified; }
    public void setNearNotified(boolean nearNotified) { this.nearNotified = nearNotified; }
}
