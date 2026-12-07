package org.example.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.example.model.Station;
import org.example.model.Train;
import org.example.model.TrainStop;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

public class RailwayRepository {
    private static class Dataset {
        public List<Station> stations = new ArrayList<>();
        public List<Train> trains = new ArrayList<>();
    }

    private final List<Station> stations = new ArrayList<>();
    private final List<Train> trains = new ArrayList<>();

    public void loadFromClasspath(String resourcePath) throws IOException {
        ObjectMapper mapper = new ObjectMapper();
        mapper.registerModule(new JavaTimeModule());

        try (InputStream is = getClass().getClassLoader().getResourceAsStream(resourcePath)) {
            if (is == null) {
                throw new IOException("Nu am gasit resursa in classpath: " + resourcePath);
            }
            Dataset dataset = mapper.readValue(is, Dataset.class);
            stations.clear();
            trains.clear();
            if (dataset.stations != null) {
                stations.addAll(dataset.stations);
            }
            if (dataset.trains != null) {
                trains.addAll(dataset.trains);
            }
        }
    }

    public List<Station> getStations() {
        return Collections.unmodifiableList(stations);
    }

    public List<Train> getTrains() {
        return Collections.unmodifiableList(trains);
    }

    public Optional<Train> findTrainById(String id) {
        return trains.stream().filter(t -> t.getId().equalsIgnoreCase(id)).findFirst();
    }

    public List<String> detectPlatformConflicts() {
        List<String> conflicts = new ArrayList<>();
        for (int i = 0; i < trains.size(); i++) {
            for (int j = i + 1; j < trains.size(); j++) {
                Train t1 = trains.get(i);
                Train t2 = trains.get(j);
                for (TrainStop s1 : t1.getRoute()) {
                    for (TrainStop s2 : t2.getRoute()) {
                        boolean sameStationAndPlatform =
                                s1.getStationCode().equals(s2.getStationCode()) &&
                                        s1.getPlatformAssigned() == s2.getPlatformAssigned();
                        boolean overlaps =
                                !s1.getDepartureTime().isBefore(s2.getArrivalTime()) &&
                                        !s2.getDepartureTime().isBefore(s1.getArrivalTime());
                        if (sameStationAndPlatform && overlaps) {
                            conflicts.add("Conflict la statia " + s1.getStationCode() +
                                    ", peron " + s1.getPlatformAssigned() +
                                    " intre " + t1.getId() + " (" + s1.getArrivalTime() + "-" + s1.getDepartureTime() + ")" +
                                    " si " + t2.getId() + " (" + s2.getArrivalTime() + "-" + s2.getDepartureTime() + ")");
                        }
                    }
                }
            }
        }
        return conflicts;
    }
}