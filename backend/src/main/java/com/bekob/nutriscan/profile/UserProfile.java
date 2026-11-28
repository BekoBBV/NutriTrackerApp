package com.bekob.nutriscan.profile;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import com.bekob.nutriscan.profile.GoalCalculator.ActivityLevel;
import com.bekob.nutriscan.profile.GoalCalculator.GoalType;
import com.bekob.nutriscan.profile.GoalCalculator.Sex;

/**
 * The single user's settings (table {@code user_profile}, exactly one row with id 1,
 * inserted by Flyway V1). V3 added the water goal, V4 the body data for the calculated goal.
 */
@Entity
@Table(name = "user_profile")
public class UserProfile {

    /** Always 1: a CHECK constraint in V1 forbids any other row. */
    static final short THE_ID = 1;

    /** The column default in V3. */
    static final int DEFAULT_WATER_GOAL_ML = 2000;

    @Id
    private Short id;

    @Column(nullable = false)
    private int dailyKcalGoal;

    /** Phase 7b, Flyway V3 (default 2000). */
    @Column(name = "daily_water_goal_ml", nullable = false)
    private int dailyWaterGoalMl;

    // ---- Phase 7c, Flyway V4: all null until onboarding is completed ----

    @Enumerated(EnumType.STRING)
    @Column(name = "sex")
    private Sex sex;

    @Column(name = "age")
    private Integer age;

    @Column(name = "height_cm")
    private Integer heightCm;

    @Column(name = "weight_kg")
    private Double weightKg;

    @Enumerated(EnumType.STRING)
    @Column(name = "activity_level")
    private ActivityLevel activityLevel;

    @Enumerated(EnumType.STRING)
    @Column(name = "goal_type")
    private GoalType goalType;

    /** True once the user typed their own kcal goal: new body data then no longer overwrites it. */
    @Column(name = "goal_overridden", nullable = false)
    private boolean goalOverridden;

    /** False = the app shows onboarding (completing or skipping it sets this). */
    @Column(name = "onboarding_done", nullable = false)
    private boolean onboardingDone;

    /** For JPA only. */
    protected UserProfile() {
    }

    UserProfile(int dailyKcalGoal) {
        this.id = THE_ID;
        this.dailyKcalGoal = dailyKcalGoal;
        this.dailyWaterGoalMl = DEFAULT_WATER_GOAL_ML;
    }

    /** All six body values are known, so the goal can be calculated. */
    boolean hasBody() {
        return sex != null && age != null && heightCm != null && weightKg != null && activityLevel != null && goalType != null;
    }

    void setBody(Sex sex, int age, int heightCm, double weightKg, ActivityLevel activityLevel, GoalType goalType) {
        this.sex = sex;
        this.age = age;
        this.heightCm = heightCm;
        this.weightKg = weightKg;
        this.activityLevel = activityLevel;
        this.goalType = goalType;
    }

    /** Only call when {@link #hasBody()}. */
    GoalCalculator.Result calculation() {
        return GoalCalculator.calculate(sex, age, heightCm, weightKg, activityLevel, goalType);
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

    public Sex getSex() {
        return sex;
    }

    public Integer getAge() {
        return age;
    }

    public Integer getHeightCm() {
        return heightCm;
    }

    public Double getWeightKg() {
        return weightKg;
    }

    public ActivityLevel getActivityLevel() {
        return activityLevel;
    }

    public GoalType getGoalType() {
        return goalType;
    }

    public boolean isGoalOverridden() {
        return goalOverridden;
    }

    void setGoalOverridden(boolean goalOverridden) {
        this.goalOverridden = goalOverridden;
    }

    public boolean isOnboardingDone() {
        return onboardingDone;
    }

    void setOnboardingDone(boolean onboardingDone) {
        this.onboardingDone = onboardingDone;
    }
}
