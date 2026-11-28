package com.bekob.nutriscan.water;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** One drink of water (table {@code water_entry}, Flyway V3). */
@Entity
@Table(name = "water_entry")
public class WaterEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "amount_ml", nullable = false)
    private int amountMl;

    @Column(name = "logged_at", nullable = false)
    private Instant loggedAt;

    /** For JPA only. */
    protected WaterEntry() {
    }

    WaterEntry(int amountMl, Instant loggedAt) {
        this.amountMl = amountMl;
        this.loggedAt = loggedAt;
    }

    public Long getId() {
        return id;
    }

    public int getAmountMl() {
        return amountMl;
    }

    public Instant getLoggedAt() {
        return loggedAt;
    }
}
