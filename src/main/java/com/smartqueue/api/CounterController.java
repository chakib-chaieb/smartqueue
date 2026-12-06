package com.smartqueue.api;

import com.smartqueue.api.Dtos.CounterView;
import com.smartqueue.api.Dtos.QueueEntry;
import com.smartqueue.api.Dtos.TicketView;
import com.smartqueue.security.CurrentUser;
import com.smartqueue.service.QueueService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Employee endpoints (role EMPLOYEE). */
@RestController
@RequestMapping("/api/counter")
public class CounterController {

    private final QueueService queue;

    public CounterController(QueueService queue) {
        this.queue = queue;
    }

    @GetMapping("/me")
    public CounterView me(@AuthenticationPrincipal CurrentUser me) {
        return queue.myCounter(me.id());
    }

    @GetMapping("/queue")
    public List<QueueEntry> waiting(@AuthenticationPrincipal CurrentUser me) {
        return queue.waitingQueue(me.id());
    }

    @PostMapping("/call-next")
    public TicketView callNext(@AuthenticationPrincipal CurrentUser me) {
        return queue.callNext(me.id());
    }

    @PostMapping("/tickets/{id}/start")
    public TicketView start(@PathVariable Long id, @AuthenticationPrincipal CurrentUser me) {
        return queue.start(me.id(), id);
    }

    @PostMapping("/tickets/{id}/complete")
    public TicketView complete(@PathVariable Long id, @AuthenticationPrincipal CurrentUser me) {
        return queue.complete(me.id(), id);
    }

    @PostMapping("/tickets/{id}/no-show")
    public TicketView noShow(@PathVariable Long id, @AuthenticationPrincipal CurrentUser me) {
        return queue.noShow(me.id(), id);
    }
}
