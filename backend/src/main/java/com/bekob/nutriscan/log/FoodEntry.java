package com.bekob.nutriscan.log;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * One logged food (table {@code food_entry}, created by Flyway V1).
 *
 * <p>The nutrition values are for the amount EATEN, calculated once when logging, so history
 * never changes if USDA or a label changes later. Never returned by a controller directly:
 * controllers return {@link FoodEntryDto}.
 */
@Entity
@Table(name = "food_entry")
public class FoodEntry {

    /** BIGSERIAL: PostgreSQL generates the id on insert. */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;
    private String brand;
    private String barcode;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Source source;

    private String aiModel;
    private Long usdaFdcId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private MealType mealType;

    @Column(nullable = false)
    private double amount;
    @Column(nullable = false)
    private String unit;

    @Column(nullable = false)
    private double kcal;

    // Explicit names: Spring turns camelCase into snake_case only where an upper-case letter sits
    // BETWEEN lower-case ones, so "carbsG" (G at the end) would become "carbsg", not "carbs_g".
    // ddl-auto=validate caught this at the first start (2026-11-27).
    @Column(name = "protein_g")
    private Double proteinG;
    @Column(name = "carbs_g")
    private Double carbsG;
    @Column(name = "fat_g")
    private Double fatG;
    @Column(name = "sugar_g")
    private Double sugarG;

    /** An exact moment (TIMESTAMPTZ). Which DAY it belongs to depends on the user's time zone. */
    @Column(nullable = false)
    private Instant loggedAt;

    /** For JPA only. */
    protected FoodEntry() {
    }

    public FoodEntry(String name, String brand, String barcode, Source source, String aiModel, Long usdaFdcId,
                     MealType mealType, double amount, String unit, double kcal, Double proteinG, Double carbsG,
                     Double fatG, Double sugarG, Instant loggedAt) {
        this.name = name;
        this.brand = brand;
        this.barcode = barcode;
        this.source = source;
        this.aiModel = aiModel;
        this.usdaFdcId = usdaFdcId;
        this.mealType = mealType;
        this.amount = amount;
        this.unit = unit;
        this.kcal = kcal;
        this.proteinG = proteinG;
        this.carbsG = carbsG;
        this.fatG = fatG;
        this.sugarG = sugarG;
        this.loggedAt = loggedAt;
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public String getBrand() { return brand; }
    public String getBarcode() { return barcode; }
    public Source getSource() { return source; }
    public String getAiModel() { return aiModel; }
    public Long getUsdaFdcId() { return usdaFdcId; }
    public MealType getMealType() { return mealType; }
    public double getAmount() { return amount; }
    public String getUnit() { return unit; }
    public double getKcal() { return kcal; }
    public Double getProteinG() { return proteinG; }
    public Double getCarbsG() { return carbsG; }
    public Double getFatG() { return fatG; }
    public Double getSugarG() { return sugarG; }
    public Instant getLoggedAt() { return loggedAt; }
}
