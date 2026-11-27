package com.bekob.nutriscan.log;

import java.time.LocalDate;

import jakarta.validation.Valid;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** The food diary: log what was eaten, see a day or the last week, delete mistakes. */
@RestController
@RequestMapping("/api/log")
public class FoodLogController {

    private final FoodLogService foodLogService;

    public FoodLogController(FoodLogService foodLogService) {
        this.foodLogService = foodLogService;
    }

    /**
     * Logs a confirmed food. Request: name, source, per-100 values, amount + unit (and optionally
     * mealType, aiModel, usdaFdcId). The server calculates the eaten values. 201 + the saved entry.
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public FoodEntryDto log(@Valid @RequestBody LogEntryRequest request) {
        return foodLogService.log(request);
    }

    /** One day grouped by meal, e.g. {@code GET /api/log?date=2026-11-27}. Without a date: today. */
    @GetMapping
    public DayLogDto day(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return date == null ? foodLogService.today() : foodLogService.day(date);
    }

    /** The last 7 days including today, one row per day, plus average protein. */
    @GetMapping("/week")
    public WeekDto week() {
        return foodLogService.week();
    }

    /** 204 No Content when deleted, 404 if the id doesn't exist. */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable long id) {
        foodLogService.delete(id);
    }
}
