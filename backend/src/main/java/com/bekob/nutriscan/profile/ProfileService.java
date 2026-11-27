package com.bekob.nutriscan.profile;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProfileService {

    private final UserProfileRepository repository;

    public ProfileService(UserProfileRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public ProfileDto get() {
        return new ProfileDto(load().getDailyKcalGoal());
    }

    /** Daily kcal goal for the Today and Week screens. */
    @Transactional(readOnly = true)
    public int dailyKcalGoal() {
        return load().getDailyKcalGoal();
    }

    /**
     * Inside a transaction, changing the loaded entity is enough: Hibernate notices the change
     * ("dirty checking") and writes an UPDATE at commit. No explicit save() needed.
     */
    @Transactional
    public ProfileDto update(ProfileDto request) {
        UserProfile profile = load();
        profile.setDailyKcalGoal(request.dailyKcalGoal());
        return new ProfileDto(profile.getDailyKcalGoal());
    }

    private UserProfile load() {
        // The row is inserted by Flyway V1, so it can only be missing if the database is broken.
        return repository.findById(UserProfile.THE_ID)
                .orElseThrow(() -> new IllegalStateException("user_profile row 1 is missing (Flyway V1 inserts it)"));
    }
}
