package org.example.service;

import java.time.LocalTime;

public class ScheduleCalculator {

    public record EffectiveTimeResult(
            LocalTime plannedTime,
            LocalTime effectiveTime,
            boolean crossesMidnight,
            boolean clampedToEndOfDay
    ) {}

    public EffectiveTimeResult computeEffectiveTime(LocalTime plannedTime, int delayMinutes, boolean clampToEndOfDay) {
        if (plannedTime == null) {
            throw new IllegalArgumentException("Ora planificata nu poate fi nula");
        }
        if (delayMinutes < 0) {
            throw new IllegalArgumentException("Intarzierea nu poate fi negativa");
        }

        long totalMinutesFromMidnight = plannedTime.toSecondOfDay() / 60L + delayMinutes;
        boolean crossesMidnight = totalMinutesFromMidnight >= 24L * 60L;

        LocalTime effective;
        boolean clamped = false;

        if (crossesMidnight && clampToEndOfDay) {
            effective = LocalTime.of(23, 59);
            clamped = true;
        } else {
            effective = plannedTime.plusMinutes(delayMinutes);
        }

        return new EffectiveTimeResult(plannedTime, effective, crossesMidnight, clamped);
    }
}