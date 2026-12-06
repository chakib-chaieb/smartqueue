package com.smartqueue;

import com.smartqueue.api.Dtos.*;
import com.smartqueue.domain.Role;
import com.smartqueue.service.AdminService;
import com.smartqueue.service.AuthService;
import com.smartqueue.service.QueueService;
import com.smartqueue.service.TicketService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/** The "essential concurrency test" of the spec: simultaneous clients and simultaneous counters. */
@SpringBootTest
class ConcurrencyTest {

    @Autowired TicketService tickets;
    @Autowired QueueService queue;
    @Autowired AdminService admin;
    @Autowired AuthService auth;

    @Test
    void tenClientsTakeTicketsAtTheSameTime() throws Exception {
        long serviceId = admin.createService(new ServiceRequest("Concurrent " + UUID.randomUUID(), null, true)).id();
        List<Long> clients = new ArrayList<>();
        for (int i = 0; i < 10; i++)
            clients.add(auth.create("C" + i, "cc-" + UUID.randomUUID() + "@t.local", "ClientPass123", Role.CLIENT).getId());

        List<TicketView> created = runConcurrently(clients.size(), i -> tickets.create(clients.get(i), serviceId));

        assertThat(created).hasSize(10);
        assertThat(created.stream().map(TicketView::ticketNumber).collect(Collectors.toSet()))
                .as("all ticket numbers distinct").hasSize(10);
        assertThat(created.stream().map(TicketView::id).collect(Collectors.toSet())).hasSize(10);
        // queue is consistent: positions 1..10 each used once
        List<Integer> positions = clients.stream()
                .flatMap(c -> tickets.mine(c).stream()).map(TicketView::position).sorted().toList();
        assertThat(positions).containsExactly(1, 2, 3, 4, 5, 6, 7, 8, 9, 10);
    }

    @Test
    void twoCountersNeverCallTheSameTicket() throws Exception {
        long serviceId = admin.createService(new ServiceRequest("Calls " + UUID.randomUUID(), null, true)).id();
        List<Long> employees = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            long e = auth.create("E" + i, "ee-" + UUID.randomUUID() + "@t.local", "EmpPass1234", Role.EMPLOYEE).getId();
            admin.createCounter(new CounterRequest("G" + i, serviceId, e, null));
            employees.add(e);
        }
        for (int i = 0; i < 4; i++) {
            long c = auth.create("C" + i, "cn-" + UUID.randomUUID() + "@t.local", "ClientPass123", Role.CLIENT).getId();
            tickets.create(c, serviceId);
        }

        List<TicketView> called = runConcurrently(employees.size(), i -> queue.callNext(employees.get(i)));

        assertThat(called).hasSize(4);
        assertThat(called.stream().map(TicketView::id).collect(Collectors.toSet()))
                .as("each counter got a different ticket").hasSize(4);
    }

    private <T> List<T> runConcurrently(int n, java.util.function.IntFunction<T> job) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(n);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<T>> futures = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            final int idx = i;
            futures.add(pool.submit(() -> {
                start.await();
                return job.apply(idx);
            }));
        }
        start.countDown();
        List<T> out = new ArrayList<>();
        for (Future<T> f : futures) out.add(f.get(30, TimeUnit.SECONDS));
        pool.shutdownNow();
        return out;
    }
}
