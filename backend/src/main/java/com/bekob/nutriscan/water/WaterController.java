package com.bekob.nutriscan.water;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Water tracking (Phase 7b). No AI, no external API: just the database. */
@RestController
@RequestMapping("/api/water")
public class WaterController {

    private final WaterService waterService;

    public WaterController(WaterService waterService) {
        this.waterService = waterService;
    }

    /** Today's total, the goal and the entries. */
    @GetMapping
    public WaterDto.Day today() {
        return waterService.today();
    }

    /** Request: {@code {"amountMl": 250}} (1-2000). 201 + the saved entry. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public WaterDto.Entry add(@Valid @RequestBody WaterDto.AddRequest request) {
        return waterService.add(request.amountMl());
    }

    /** 204 when deleted ("Undo" in the app), 404 if the id doesn't exist. */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable long id) {
        waterService.delete(id);
    }
}
