package com.smartqueue.service;

import com.smartqueue.domain.Ticket;
import com.smartqueue.repo.TicketRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.List;

/** Average processing time per service: estimated wait = tickets ahead x average duration. */
@Component
public class QueueMetrics {

    private final TicketRepository tickets;
    private final double defaultMinutes;

    public QueueMetrics(TicketRepository tickets, @Value("${smartqueue.default-avg-minutes:5}") double defaultMinutes) {
        this.tickets = tickets;
        this.defaultMinutes = defaultMinutes;
    }

    /** Mean of (completedAt - calledAt) over the last 50 completed tickets; default when no history. */
    @Transactional(readOnly = true)
    public double avgProcessingMinutes(Long serviceId) {
        List<Ticket> done = tickets.recentCompleted(serviceId, PageRequest.of(0, 50));
        double avg = done.stream()
                .filter(t -> t.getCompletedAt() != null)
                .mapToDouble(t -> Duration.between(t.getCalledAt(), t.getCompletedAt()).toMillis() / 60000.0)
                .average().orElse(defaultMinutes);
        return Math.max(avg, 0.1);
    }
}
