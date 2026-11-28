package com.bekob.nutriscan.profile;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * The single user's settings (table {@code user_profile}, exactly one row with id 1,
 * inserted by Flyway V1). Phase 7 adds body data and a calculated goal.
 */
@Entity
@Table(name = "user_profile")
public class UserProfile {

    /** Always 1: a CHECK constraint in V1 forbids any other row. */
    static final short THE_ID = 1;

    @Id
    private Short id;

    @Column(nullable = false)
    private int dailyKcalGoal;

    /** Phase 7b, Flyway V3 (default 2000). */
    @Column(name = "daily_water_goal_ml", nullable = false)
    private int dailyWaterGoalMl;

    /** For JPA only. */
    protected UserProfile() {
    }

    UserProfile(int dailyKcalGoal) {
        this.id = THE_ID;
        this.dailyKcalGoal = dailyKcalGoal;
    }

    public int getDailyKcalGoal() {
        return dailyKcalGoal;
    }

    void setDailyKcalGoal(int dailyKcalGoal) {
        this.dailyKcalGoal = dailyKcalGoal;
    }

    public int getDailyWaterGoalMl() {
        return dailyWaterGoalMl;
    }

    void setDailyWaterGoalMl(int dailyWaterGoalMl) {
        this.dailyWaterGoalMl = dailyWaterGoalMl;
    }
}
