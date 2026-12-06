package com.smartqueue.repo;

import com.smartqueue.domain.Ticket;
import com.smartqueue.domain.TicketStatus;
import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface TicketRepository extends JpaRepository<Ticket, Long> {

    List<Ticket> findByUserIdOrderByIdDesc(Long userId);

    boolean existsByUserIdAndServiceIdAndStatusIn(Long userId, Long serviceId, Collection<TicketStatus> statuses);

    List<Ticket> findByCounterIdAndStatusIn(Long counterId, Collection<TicketStatus> statuses);

    List<Ticket> findByServiceIdAndStatusOrderById(Long serviceId, TicketStatus status);

    long countByServiceIdAndStatus(Long serviceId, TicketStatus status);

    @Query("select count(t) from Ticket t where t.service.id = :sid and t.status = com.smartqueue.domain.TicketStatus.WAITING and t.id < :id")
    long countWaitingAhead(@Param("sid") Long serviceId, @Param("id") Long ticketId);

    /**
     * Oldest WAITING ticket of a service, locked FOR UPDATE SKIP LOCKED so that two counters
     * calling at the same time never receive the same ticket.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "-2"))
    @Query("select t from Ticket t where t.service.id = :sid and t.status = com.smartqueue.domain.TicketStatus.WAITING order by t.id")
    List<Ticket> lockNextWaiting(@Param("sid") Long serviceId, Pageable page);

    @Query("select t.status, count(t) from Ticket t group by t.status")
    List<Object[]> countByStatus();

    @Query("select t from Ticket t where t.status = com.smartqueue.domain.TicketStatus.COMPLETED and t.service.id = :sid and t.calledAt is not null order by t.id desc")
    List<Ticket> recentCompleted(@Param("sid") Long serviceId, Pageable page);

    @Query("select t from Ticket t where t.calledAt is not null order by t.id desc")
    List<Ticket> recentCalled(Pageable page);

    List<Ticket> findAllByOrderByIdDesc(Pageable page);

    List<Ticket> findByStatusOrderByIdDesc(TicketStatus status, Pageable page);
}
