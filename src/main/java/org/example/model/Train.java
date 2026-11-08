package org.example.model;

import java.util.ArrayList;
import java.util.List;

public class Train {
    private final String id;
    private final List<TrainStop> stops;

    public Train(String id) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("ID tren invalid");
        }

        this.id = id;
        this.stops = new ArrayList<>();
    }

    public void addStop(TrainStop stop) {
        if (stop == null) {
            throw new IllegalArgumentException("Oprire invalida");
        }

        stops.add(stop);
    }

    
    public void clearStops() {
        stops.clear();
    }

    public String getId() {
        return id;
    }

    public List<TrainStop> getStops() {
        return List.copyOf(stops);
    }
}