package com.bekob.nutriscan.log;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bekob.nutriscan.common.BadInputException;
import com.bekob.nutriscan.common.NotFoundException;
import com.bekob.nutriscan.nutrition.NutritionMath;
import com.bekob.nutriscan.nutrition.Per100;
import com.bekob.nutriscan.profile.ProfileService;

/**
 * The food log: save what was eaten, and summarize a day or the last week.
 *
 * <p>All "which day is it?" logic uses the injected {@link Clock} (user's time zone,
 * Europe/Sofia), never the server's own time zone.
 */
@Service
public class FoodLogService {

    static final int WEEK_DAYS = 7;

    private final FoodEntryRepository repository;
    private final ProfileService profileService;
    private final Clock clock;

    public FoodLogService(FoodEntryRepository repository, ProfileService profileService, Clock clock) {
        this.repository = repository;
        this.profileService = profileService;
        this.clock = clock;
    }

    /** Saves an entry. The server scales the per-100 values to the amount (in Java, not by AI). */
    @Transactional
    public FoodEntryDto log(LogEntryRequest r) {
        Instant now = clock.instant();
        MealType meal = r.mealType() != null ? r.mealType()
                : MealType.forTime(now.atZone(clock.getZone()).toLocalTime());
        Per100 p = r.per100();
        double amount = r.amount();

        FoodEntry entry = new FoodEntry(
                r.name().strip(), blankToNull(r.brand()), blankToNull(r.barcode()), r.source(),
                blankToNull(r.aiModel()), r.usdaFdcId(), meal, amount, r.unit(),
                NutritionMath.scale(p.kcal(), amount),
                NutritionMath.scale(p.proteinG(), amount),
                NutritionMath.scale(p.carbsG(), amount),
                NutritionMath.scale(p.fatG(), amount),
                NutritionMath.scale(p.sugarG(), amount),
                now);
        return FoodEntryDto.from(repository.save(entry));
    }

    /** Dates outside this range are typos or attacks; they would also overflow the date math. */
    static final LocalDate EARLIEST = LocalDate.of(2000, 1, 1);
    static final LocalDate LATEST = LocalDate.of(2100, 12, 31);

    /** One day (in the user's time zone), grouped by meal, with totals and the verified share. */
    @Transactional(readOnly = true)
    public DayLogDto day(LocalDate date) {
        if (date.isBefore(EARLIEST) || date.isAfter(LATEST)) {
            throw new BadInputException("Date must be between " + EARLIEST + " and " + LATEST + ".");
        }
        ZoneId zone = clock.getZone();
        List<FoodEntry> entries = repository.findByLoggedAtGreaterThanEqualAndLoggedAtLessThanOrderByLoggedAtAsc(
                startOf(date, zone), startOf(date.plusDays(1), zone));

        // EnumMap keeps the enum order: BREAKFAST, LUNCH, DINNER, SNACK.
        Map<MealType, List<FoodEntry>> byMeal = new EnumMap<>(MealType.class);
        for (MealType m : MealType.values()) {
            byMeal.put(m, new ArrayList<>());
        }
        entries.forEach(e -> byMeal.get(e.getMealType()).add(e));

        List<DayLogDto.Meal> meals = new ArrayList<>();
        byMeal.forEach((meal, list) -> meals.add(new DayLogDto.Meal(meal, MacroTotals.of(list),
                list.stream().map(FoodEntryDto::from).toList())));

        MacroTotals totals = MacroTotals.of(entries);
        int goal = profileService.dailyKcalGoal();
        return new DayLogDto(date, goal, totals, NutritionMath.round1(goal - totals.kcal()),
                verifiedPercent(entries, totals.kcal()), meals);
    }

    /**
     * Today (user's time zone). Needs its own @Transactional: calling day() from inside this
     * class skips Spring's proxy, so day()'s annotation would not apply (code review finding).
     */
    @Transactional(readOnly = true)
    public DayLogDto today() {
        return day(LocalDate.now(clock));
    }

    /** The last 7 days including today, one row per day (0 for days without entries). */
    @Transactional(readOnly = true)
    public WeekDto week() {
        ZoneId zone = clock.getZone();
        LocalDate to = LocalDate.now(clock);
        LocalDate from = to.minusDays(WEEK_DAYS - 1);

        // One query for the whole week, then group by the user's local date in Java.
        Map<LocalDate, List<FoodEntry>> byDay = new TreeMap<>();
        for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
            byDay.put(d, new ArrayList<>());
        }
        repository.findByLoggedAtGreaterThanEqualAndLoggedAtLessThanOrderByLoggedAtAsc(
                        startOf(from, zone), startOf(to.plusDays(1), zone))
                .forEach(e -> byDay.get(e.getLoggedAt().atZone(zone).toLocalDate()).add(e));

        int goal = profileService.dailyKcalGoal();
        List<WeekDto.Day> days = new ArrayList<>();
        double proteinSum = 0;
        int loggedDays = 0;
        for (Map.Entry<LocalDate, List<FoodEntry>> day : byDay.entrySet()) {
            MacroTotals t = MacroTotals.of(day.getValue());
            days.add(new WeekDto.Day(day.getKey(), t.kcal(), t.proteinG(), day.getValue().size(), t.kcal() > goal));
            if (!day.getValue().isEmpty()) {
                proteinSum += t.proteinG();
                loggedDays++;
            }
        }
        Double avgProtein = loggedDays == 0 ? null : NutritionMath.round1(proteinSum / loggedDays);
        return new WeekDto(from, to, goal, List.copyOf(days), avgProtein, loggedDays);
    }

    @Transactional
    public void delete(long id) {
        if (!repository.existsById(id)) {
            throw new NotFoundException("Log entry " + id + " not found.");
        }
        repository.deleteById(id);
    }

    /**
     * % of the day's kcal whose amount is real (label, barcode, manual), rounded.
     * null when nothing was eaten: "0 %" would wrongly suggest everything was estimated.
     */
    static Integer verifiedPercent(List<FoodEntry> entries, double totalKcal) {
        if (totalKcal <= 0) {
            return null;
        }
        double verifiedKcal = entries.stream().filter(e -> e.getSource().verified()).mapToDouble(FoodEntry::getKcal).sum();
        return (int) Math.round(verifiedKcal * 100 / totalKcal);
    }

    /** Midnight of that date in the user's zone, as an exact moment (handles DST days). */
    private static Instant startOf(LocalDate date, ZoneId zone) {
        return ZonedDateTime.of(date.atStartOfDay(), zone).toInstant();
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }
}
