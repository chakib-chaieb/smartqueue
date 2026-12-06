package com.smartqueue.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Single-row counter locked (SELECT ... FOR UPDATE) to generate unique ticket numbers. */
@Entity
@Table(name = "ticket_sequence")
public class TicketSequence {

    @Id
    private String name;

    @Column(name = "current_value", nullable = false)
    private long value;

    protected TicketSequence() {
    }

    public TicketSequence(String name) {
        this.name = name;
    }

    public long next() {
        return ++value;
    }
}
