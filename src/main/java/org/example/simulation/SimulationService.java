package org.example.simulation;

import org.example.database.*;
import org.example.model.*;
import java.sql.*;
import java.time.*;
import java.util.*;

public class SimulationService {

    private final TrainRepository repository = new TrainRepository();

    public synchronized String addDelay(String trainId, int stationId, int minutes)
            throws SQLException {
        Train t = repository.findById(trainId);
        if (t == null) {
            throw new IllegalArgumentException("Tren inexistent");
        }

        DelaySimulator.applyDelay(t, stationId, minutes);
        repository.updateDelays(t);

        return "Intarziere aplicata trenului " + trainId + ": +" + minutes + " minute";
    }

    public synchronized String resolve() throws SQLException {
        List<Train> trains = repository.findAll();
        List<ConflictEngine.Event> events = ConflictEngine.resolve(trains);

        try (Connection c = DatabaseManager.getConnection()) {
            c.setAutoCommit(false);
            try {
                for (Train t : trains) {
                    repository.updateDelaysInTransaction(c, t);
                }

                try (PreparedStatement p = c.prepareStatement(
                        "INSERT INTO conflict_log(created_at,station_id,train_id,delay_added,details) "
                                + "VALUES(?,?,?,?,?)")) {
                    for (ConflictEngine.Event e : events) {
                        p.setString(1, LocalDateTime.now().toString());
                        p.setInt(2, e.stationId());
                        p.setString(3, e.trainId());
                        p.setInt(4, e.addedMinutes());
                        p.setString(5, e.description());
                        p.addBatch();
                    }
                    p.executeBatch();
                }

                c.commit();
            } catch (Exception e) {
                c.rollback();
                throw e;
            }
        }

        return "Conflicte rezolvate: " + events.size() + "; " + events;
    }
}
