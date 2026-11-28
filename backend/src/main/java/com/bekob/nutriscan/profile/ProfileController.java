package com.bekob.nutriscan.profile;

import jakarta.validation.Valid;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The user's settings: goals (kcal, water), and since Phase 7c body data with a calculated,
 * explained kcal goal (Mifflin-St Jeor, see {@link GoalCalculator}).
 */
@RestController
@RequestMapping("/api/profile")
public class ProfileController {

    private final ProfileService profileService;

    public ProfileController(ProfileService profileService) {
        this.profileService = profileService;
    }

    @GetMapping
    public ProfileDto get() {
        return profileService.get();
    }

    /** Request: {@code {"dailyKcalGoal": 2200, "dailyWaterGoalMl": 2500}} (water optional). */
    @PutMapping
    public ProfileDto updateGoals(@Valid @RequestBody ProfileDto.Goals request) {
        return profileService.updateGoals(request);
    }

    /**
     * Onboarding / "Your body" in Settings. Request: sex (MALE/FEMALE), age, heightCm, weightKg,
     * activityLevel (SEDENTARY..VERY_ACTIVE), goalType (LOSE/MAINTAIN/GAIN). Response includes the
     * calculation with its steps.
     */
    @PutMapping("/body")
    public ProfileDto saveBody(@Valid @RequestBody ProfileDto.Body request) {
        return profileService.saveBody(request);
    }

    @PostMapping("/onboarding/skip")
    public ProfileDto skipOnboarding() {
        return profileService.skipOnboarding();
    }

    /** Back from "set by you" to the calculated goal. 400 without body data. */
    @PostMapping("/goal/calculated")
    public ProfileDto useCalculatedGoal() {
        return profileService.useCalculatedGoal();
    }
}
