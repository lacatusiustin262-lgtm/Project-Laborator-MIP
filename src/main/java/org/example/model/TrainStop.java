package org.example.model;

import java.time.LocalTime;

public class TrainStop {

    private final Station station;
    private final LocalTime plannedArrival;
    private final LocalTime plannedDeparture;

    private int delayMinutes;

    public TrainStop(Station station, LocalTime plannedArrival, LocalTime plannedDeparture) {
        if (station == null) {
            throw new IllegalArgumentException("Gara este obligatorie!");
        }

        this.station = station;
        this.plannedArrival = plannedArrival;
        this.plannedDeparture = plannedDeparture;
        this.delayMinutes = 0;
    }

    public Station getStation() {
        return station;
    }

    public LocalTime getPlannedArrival() {
        return plannedArrival;
    }

    public LocalTime getPlannedDeparture() {
        return plannedDeparture;
    }

    public int getDelayMinutes() {
        return delayMinutes;
    }

    public LocalTime getEffectiveArrival() {
        if (plannedArrival == null) {
            return null;
        }

        return plannedArrival.plusMinutes(delayMinutes);
    }

    public LocalTime getEffectiveDeparture() {
        if (plannedDeparture == null) {
            return null;
        }

        return plannedDeparture.plusMinutes(delayMinutes);
    }

    public void setDelayMinutes(int delayMinutes) {
        if (delayMinutes < 0) {
            throw new IllegalArgumentException("Intarzierea nu poate fi negativa!");
        }

        this.delayMinutes = delayMinutes;
    }
}
