package com.bekob.nutriscan.profile;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bekob.nutriscan.common.BadInputException;

/**
 * The single profile row. Changing the loaded entity inside a transaction is enough: Hibernate
 * notices the change ("dirty checking") and writes an UPDATE at commit; no explicit save() needed.
 */
@Service
public class ProfileService {

    private final UserProfileRepository repository;

    public ProfileService(UserProfileRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public ProfileDto get() {
        return toDto(load());
    }

    /** Daily kcal goal for the Today and Week screens. */
    @Transactional(readOnly = true)
    public int dailyKcalGoal() {
        return load().getDailyKcalGoal();
    }

    /** Daily water goal in ml (Phase 7b) for the water card. */
    @Transactional(readOnly = true)
    public int dailyWaterGoalMl() {
        return load().getDailyWaterGoalMl();
    }

    /**
     * Goals typed in Settings. A kcal goal different from the calculated one marks the goal as
     * "set by you", so later body changes don't overwrite it; typing exactly the suggestion un-marks it.
     */
    @Transactional
    public ProfileDto updateGoals(ProfileDto.Goals request) {
        UserProfile p = load();
        p.setDailyKcalGoal(request.dailyKcalGoal());
        if (request.dailyWaterGoalMl() != null) {
            p.setDailyWaterGoalMl(request.dailyWaterGoalMl());
        }
        if (p.hasBody()) {
            p.setGoalOverridden(request.dailyKcalGoal() != p.calculation().suggestedKcal());
        }
        return toDto(p);
    }

    /**
     * Body data from onboarding or Settings. The kcal goal follows the calculation unless the user
     * set their own. The water goal is suggested once, at the first onboarding, and only if it is still the
     * default: a water goal chosen in Settings before onboarding is kept (code review, Phase 8).
     */
    @Transactional
    public ProfileDto saveBody(ProfileDto.Body b) {
        UserProfile p = load();
        boolean firstTime = !p.hasBody();
        p.setBody(b.sex(), b.age(), b.heightCm(), b.weightKg(), b.activityLevel(), b.goalType());
        p.setOnboardingDone(true);
        GoalCalculator.Result result = p.calculation();
        if (!p.isGoalOverridden()) {
            p.setDailyKcalGoal(result.suggestedKcal());
        }
        if (firstTime && p.getDailyWaterGoalMl() == UserProfile.DEFAULT_WATER_GOAL_ML) {
            p.setDailyWaterGoalMl(result.suggestedWaterMl());
        }
        return toDto(p);
    }

    /** "Skip" in onboarding: keep the current goal, don't ask again. */
    @Transactional
    public ProfileDto skipOnboarding() {
        UserProfile p = load();
        p.setOnboardingDone(true);
        return toDto(p);
    }

    /** "Use calculated goal" in Settings. */
    @Transactional
    public ProfileDto useCalculatedGoal() {
        UserProfile p = load();
        if (!p.hasBody()) {
            throw new BadInputException("Enter your body data first, then the goal can be calculated.");
        }
        p.setGoalOverridden(false);
        p.setDailyKcalGoal(p.calculation().suggestedKcal());
        return toDto(p);
    }

    static ProfileDto toDto(UserProfile p) {
        ProfileDto.Body body = p.hasBody()
                ? new ProfileDto.Body(p.getSex(), p.getAge(), p.getHeightCm(), p.getWeightKg(), p.getActivityLevel(), p.getGoalType())
                : null;
        return new ProfileDto(p.getDailyKcalGoal(), p.getDailyWaterGoalMl(), p.isOnboardingDone(), p.isGoalOverridden(),
                body, p.hasBody() ? p.calculation() : null);
    }

    private UserProfile load() {
        // The row is inserted by Flyway V1, so it can only be missing if the database is broken.
        return repository.findById(UserProfile.THE_ID)
                .orElseThrow(() -> new IllegalStateException("user_profile row 1 is missing (Flyway V1 inserts it)"));
    }
}
