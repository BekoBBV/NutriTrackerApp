package com.bekob.nutriscan.profile;

import jakarta.validation.Valid;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The user's settings. For now only the daily kcal goal (Phase 7 adds body data). */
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

    /** Request: {@code {"dailyKcalGoal": 2200}} (800-6000). */
    @PutMapping
    public ProfileDto update(@Valid @RequestBody ProfileDto request) {
        return profileService.update(request);
    }
}
