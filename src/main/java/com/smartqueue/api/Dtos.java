package com.smartqueue.api;

import com.smartqueue.domain.CounterStatus;
import com.smartqueue.domain.Role;
import com.smartqueue.domain.TicketStatus;
import jakarta.validation.constraints.*;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public final class Dtos {
    private Dtos() {
    }

    // ---- requests ----
    public record RegisterRequest(@NotBlank @Size(max = 100) String fullName,
                                  @NotBlank @Email @Size(max = 150) String email,
                                  @NotBlank @Size(min = 8, max = 100) String password) {
    }

    public record LoginRequest(@NotBlank String email, @NotBlank String password) {
    }

    public record CreateUserRequest(@NotBlank @Size(max = 100) String fullName,
                                    @NotBlank @Email @Size(max = 150) String email,
                                    @NotBlank @Size(min = 8, max = 100) String password,
                                    @NotNull Role role) {
    }

    public record ActiveRequest(boolean active) {
    }

    public record ServiceRequest(@NotBlank @Size(max = 150) String name,
                                 @Size(max = 500) String description,
                                 Boolean active) {
    }

    public record CounterRequest(@NotBlank @Size(max = 100) String name,
                                 @NotNull Long serviceId,
                                 Long employeeId,
                                 CounterStatus status) {
    }

    public record CreateTicketRequest(@NotNull Long serviceId) {
    }

    // ---- responses ----
    public record UserView(Long id, String fullName, String email, Role role, boolean active) {
    }

    public record AuthResponse(String token, UserView user) {
    }

    public record ServiceView(Long id, String name, String description, boolean active,
                              long waiting, int estimatedWaitMinutes) {
    }

    public record TicketView(Long id, String ticketNumber, Long serviceId, String serviceName,
                             TicketStatus status, Integer position, Integer estimatedMinutes,
                             String counterName, Instant createdAt, Instant calledAt, Instant completedAt) {
    }

    public record CounterView(Long id, String name, Long serviceId, String serviceName, CounterStatus status,
                              Long employeeId, String employeeName, TicketView currentTicket, long waitingCount) {
    }

    public record QueueEntry(Long ticketId, String ticketNumber, int position, Instant createdAt) {
    }

    public record NotificationView(Long id, Long ticketId, String message, boolean read, Instant createdAt) {
    }

    public record ServiceStats(Long serviceId, String name, long waiting, long total, long completed,
                               double avgProcessingMinutes) {
    }

    public record Stats(long totalTickets, Map<TicketStatus, Long> byStatus,
                        double avgWaitMinutes, double avgProcessingMinutes, List<ServiceStats> services) {
    }
}
