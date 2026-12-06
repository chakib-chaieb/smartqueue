package com.smartqueue.service;

import com.smartqueue.api.ApiException;
import com.smartqueue.api.Dtos.NotificationView;
import com.smartqueue.domain.Notification;
import com.smartqueue.domain.Ticket;
import com.smartqueue.realtime.RealtimeHub;
import com.smartqueue.repo.NotificationRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class NotificationService {

    private final NotificationRepository repo;
    private final RealtimeHub hub;

    public NotificationService(NotificationRepository repo, RealtimeHub hub) {
        this.repo = repo;
        this.hub = hub;
    }

    /** Stores a notification and pushes it to the ticket owner over WebSocket (after commit). */
    @Transactional
    public void notify(Ticket t, String message) {
        repo.save(new Notification(t.getUser(), t, message));
        hub.ticketChanged(t.getUser().getId(), t.getId(), t.getStatus().name(), message);
    }

    @Transactional(readOnly = true)
    public List<NotificationView> mine(Long userId) {
        return repo.findByUserIdOrderByIdDesc(userId, PageRequest.of(0, 50)).stream()
                .map(n -> new NotificationView(n.getId(), n.getTicket() == null ? null : n.getTicket().getId(),
                        n.getMessage(), n.isRead(), n.getCreatedAt()))
                .toList();
    }

    @Transactional
    public void markRead(Long userId, Long id) {
        Notification n = repo.findById(id).orElseThrow(() -> ApiException.notFound("Notification not found"));
        if (!n.getUser().getId().equals(userId)) throw ApiException.forbidden("Not your notification");
        n.setRead(true);
    }
}
