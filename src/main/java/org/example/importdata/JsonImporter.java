package org.example.importdata;

import com.fasterxml.jackson.databind.*;
import org.example.database.*;
import org.example.model.*;
import org.example.simulation.TrainValidator;

import java.nio.file.*;
import java.sql.*;
import java.time.*;
import java.util.*;

public class JsonImporter {

    public String importIfEmpty(Path file) throws Exception {
        JsonNode root = new ObjectMapper().readTree(Files.readString(file));

        if (!root.has("stations") || !root.get("stations").isArray()
                || !root.has("trains") || !root.get("trains").isArray()) {
            throw new IllegalArgumentException("JSON necesita stations si trains");
        }

        StationRepository sr = new StationRepository();
        TrainRepository tr = new TrainRepository();

        if (!sr.findAll().isEmpty() || !tr.findAll().isEmpty()) {
            return "Import omis: exista deja date; nu suprascriem simularea";
        }

        Map<Integer, Station> stations = new LinkedHashMap<>();

        for (JsonNode n : root.get("stations")) {
            Station s = new Station(
                    n.path("id").asInt(),
                    n.path("name").asText(),
                    n.path("platformCount").asInt());

            if (stations.putIfAbsent(s.getId(), s) != null) {
                throw new IllegalArgumentException("ID gara duplicat");
            }
        }

        List<Train> trains = new ArrayList<>();
        Set<String> ids = new HashSet<>();

        for (JsonNode n : root.get("trains")) {
            Train t = new Train(n.path("id").asText());

            if (!ids.add(t.getId())) {
                throw new IllegalArgumentException("Tren duplicat");
            }

            for (JsonNode stop : n.path("stops")) {
                Station station = stations.get(stop.path("stationId").asInt());
                if (station == null) {
                    throw new IllegalArgumentException("Referinta gara invalida");
                }

                String a = stop.path("arrival").asText("");
                String d = stop.path("departure").asText("");

                t.addStop(new TrainStop(
                        station,
                        a.isBlank() ? null : LocalTime.parse(a),
                        d.isBlank() ? null : LocalTime.parse(d)));
            }

            TrainValidator.validate(t);
            trains.add(t);
        }

        try (Connection c = DatabaseManager.getConnection()) {
            c.setAutoCommit(false);

            try {
                for (Station s : stations.values()) {
                    sr.saveInTransaction(c, s);
                }

                for (Train t : trains) {
                    tr.saveInTransaction(c, t);
                }

                c.commit();
            } catch (Exception e) {
                c.rollback();
                throw e;
            }
        }

        return "Import reusit: " + stations.size() + " gari, " + trains.size() + " trenuri";
    }
}
