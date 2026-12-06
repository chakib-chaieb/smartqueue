package com.smartqueue.service;

import com.smartqueue.api.Dtos.ServiceStats;
import com.smartqueue.api.Dtos.Stats;
import com.smartqueue.domain.Ticket;
import com.smartqueue.domain.TicketStatus;
import com.smartqueue.repo.ServiceTypeRepository;
import com.smartqueue.repo.TicketRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

@Service
public class StatsService {

    private final TicketRepository tickets;
    private final ServiceTypeRepository services;
    private final QueueMetrics metrics;

    public StatsService(TicketRepository tickets, ServiceTypeRepository services, QueueMetrics metrics) {
        this.tickets = tickets;
        this.services = services;
        this.metrics = metrics;
    }

    @Transactional(readOnly = true)
    public Stats global() {
        Map<TicketStatus, Long> byStatus = new EnumMap<>(TicketStatus.class);
        for (TicketStatus s : TicketStatus.values()) byStatus.put(s, 0L);
        long total = 0;
        for (Object[] row : tickets.countByStatus()) {
            byStatus.put((TicketStatus) row[0], (Long) row[1]);
            total += (Long) row[1];
        }
        List<Ticket> called = tickets.recentCalled(PageRequest.of(0, 500));
        double avgWait = called.stream()
                .mapToDouble(t -> Duration.between(t.getCreatedAt(), t.getCalledAt()).toMillis() / 60000.0)
                .average().orElse(0);
        double avgProc = called.stream().filter(t -> t.getStatus() == TicketStatus.COMPLETED)
                .mapToDouble(t -> Duration.between(t.getCalledAt(), t.getCompletedAt()).toMillis() / 60000.0)
                .average().orElse(0);

        List<ServiceStats> perService = services.findAll().stream().map(s -> {
            long waiting = tickets.countByServiceIdAndStatus(s.getId(), TicketStatus.WAITING);
            long completed = tickets.countByServiceIdAndStatus(s.getId(), TicketStatus.COMPLETED);
            long all = 0;
            for (TicketStatus st : TicketStatus.values()) all += tickets.countByServiceIdAndStatus(s.getId(), st);
            return new ServiceStats(s.getId(), s.getName(), waiting, all, completed, metrics.avgProcessingMinutes(s.getId()));
        }).toList();
        return new Stats(total, byStatus, round(avgWait), round(avgProc), perService);
    }

    private static double round(double v) {
        return Math.round(v * 100.0) / 100.0;
    }
}
