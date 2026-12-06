package com.smartqueue.domain;

import jakarta.persistence.*;

@Entity
@Table(name = "counters")
public class Counter {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String name;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "service_id")
    private ServiceType service;

    /** One employee works at most one counter (unique). */
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "employee_id", unique = true)
    private AppUser employee;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CounterStatus status = CounterStatus.ACTIVE;

    protected Counter() {
    }

    public Counter(String name, ServiceType service, AppUser employee) {
        this.name = name;
        this.service = service;
        this.employee = employee;
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public ServiceType getService() { return service; }
    public void setService(ServiceType service) { this.service = service; }
    public AppUser getEmployee() { return employee; }
    public void setEmployee(AppUser employee) { this.employee = employee; }
    public CounterStatus getStatus() { return status; }
    public void setStatus(CounterStatus status) { this.status = status; }
}
