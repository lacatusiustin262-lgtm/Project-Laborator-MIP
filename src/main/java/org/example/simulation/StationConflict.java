package org.example.simulation;

import java.time.LocalTime;

public class StationConflict {

    private final int stationId;
    private final String trainId1;
    private final String trainId2;
    private final LocalTime conflictTime;

    public StationConflict(int stationId,
                           String trainId1,
                           String trainId2,
                           LocalTime conflictTime) {

        this.stationId = stationId;
        this.trainId1 = trainId1;
        this.trainId2 = trainId2;
        this.conflictTime = conflictTime;
    }

    public int getStationId() {
        return stationId;
    }

    public String getTrainId1() {
        return trainId1;
    }

    public String getTrainId2() {
        return trainId2;
    }

    public LocalTime getConflictTime() {
        return conflictTime;
    }

    @Override
    public String toString() {
        return "Conflict in gara " + stationId
                + " intre trenurile " + trainId1
                + " si " + trainId2
                + " la ora " + conflictTime;
    }
}
