package org.example.model;

import java.time.LocalDateTime;

public class DelayRecord {
    private final String trainId;
    private final String stationCode;
    private final int addedMinutes;
    private final int totalDelayAfter;
    private final LocalDateTime timestamp;
    private final String actorUsername;
    private final String note;

    public DelayRecord(
            String trainId,
            String stationCode,
            int addedMinutes,
            int totalDelayAfter,
            LocalDateTime timestamp,
            String actorUsername,
            String note
    ) {
        this.trainId = trainId;
        this.stationCode = stationCode;
        this.addedMinutes = addedMinutes;
        this.totalDelayAfter = totalDelayAfter;
        this.timestamp = timestamp;
        this.actorUsername = actorUsername;
        this.note = note;
    }

    public String getTrainId() {
        return trainId;
    }

    public String getStationCode() {
        return stationCode;
    }

    public int getAddedMinutes() {
        return addedMinutes;
    }

    public int getTotalDelayAfter() {
        return totalDelayAfter;
    }

    public LocalDateTime getTimestamp() {
        return timestamp;
    }

    public String getActorUsername() {
        return actorUsername;
    }

    public String getNote() {
        return note;
    }
}
