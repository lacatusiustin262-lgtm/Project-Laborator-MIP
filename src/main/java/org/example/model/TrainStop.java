package org.example.model;

import java.time.LocalTime;

public class TrainStop {
    private String stationCode;
    private LocalTime arrivalTime;
    private LocalTime departureTime;
    private int platformAssigned;

    public TrainStop() {
    }

    public TrainStop(String stationCode, LocalTime arrivalTime, LocalTime departureTime, int platformAssigned) {
        if (stationCode == null || stationCode.isBlank()) {
            throw new IllegalArgumentException("Codul statiei la oprire este obligatoriu");
        }
        if (arrivalTime == null || departureTime == null) {
            throw new IllegalArgumentException("Orele de sosire si plecare sunt obligatorii");
        }
        if (departureTime.isBefore(arrivalTime)) {
            throw new IllegalArgumentException("Ora de plecare nu poate fi inainte de sosire");
        }
        if (platformAssigned <= 0) {
            throw new IllegalArgumentException("Numarul peronului trebuie sa fie > 0");
        }
        this.stationCode = stationCode;
        this.arrivalTime = arrivalTime;
        this.departureTime = departureTime;
        this.platformAssigned = platformAssigned;
    }

    public void updateSchedule(int delayMinutes) {
        if (arrivalTime != null) {
            arrivalTime = arrivalTime.plusMinutes(delayMinutes);
        }
        if (departureTime != null) {
            departureTime = departureTime.plusMinutes(delayMinutes);
        }
    }

    public String getStationCode() {
        return stationCode;
    }

    public LocalTime getArrivalTime() {
        return arrivalTime;
    }

    public LocalTime getDepartureTime() {
        return departureTime;
    }

    public int getPlatformAssigned() {
        return platformAssigned;
    }
}