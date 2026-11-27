package com.bekob.nutriscan.log;

import java.time.LocalDate;
import java.util.List;

/**
 * Response of {@code GET /api/log/week}: the last 7 days including today, oldest first.
 *
 * @param days             always 7 rows; days without entries have 0 kcal
 * @param averageProteinG  average over the days that have at least one entry (null if none),
 *                         so a day you didn't log doesn't drag the average down
 * @param loggedDays       how many of the 7 days have entries
 */
public record WeekDto(
        LocalDate from,
        LocalDate to,
        int goalKcal,
        List<Day> days,
        Double averageProteinG,
        int loggedDays) {

    /**
     * @param overGoal kcal above the CURRENT daily goal (shown orange in the app). Known limitation:
     *                 the goal isn't stored per day, so changing it re-colours past days.
     */
    public record Day(LocalDate date, double kcal, double proteinG, int entries, boolean overGoal) {
    }
}
