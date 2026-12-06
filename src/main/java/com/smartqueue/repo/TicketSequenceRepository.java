package com.smartqueue.repo;

import com.smartqueue.domain.TicketSequence;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface TicketSequenceRepository extends JpaRepository<TicketSequence, String> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from TicketSequence s where s.name = :name")
    Optional<TicketSequence> lockByName(@Param("name") String name);
}
