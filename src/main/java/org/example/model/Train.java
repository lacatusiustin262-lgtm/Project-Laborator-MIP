package org.example.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class Train {
    private String id;
    private String name;
    private String type;
    private int delayMinutes;
    private List<TrainStop> route = new ArrayList<>();

    public Train() {
    }

    public Train(String id, String name, String type, int delayMinutes, List<TrainStop> route) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("ID-ul trenului este obligatoriu");
        }
        this.id = id;
        this.name = name;
        this.type = type;
        this.delayMinutes = Math.max(0, delayMinutes);
        if (route != null) {
            this.route.addAll(route);
            applyDelayToRoute(this.delayMinutes);
        }
    }

    public void addDelay(int mins) {
        if (mins < 0) {
            throw new IllegalArgumentException("Intarzierea nu poate fi negativa");
        }
        this.delayMinutes += mins;
        applyDelayToRoute(mins);
    }

    private void applyDelayToRoute(int mins) {
        for (TrainStop stop : route) {
            stop.updateSchedule(mins);
        }
    }

    public List<TrainStop> getRoute() {
        return Collections.unmodifiableList(route);
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getType() {
        return type;
    }

    public int getDelayMinutes() {
        return delayMinutes;
    }
}