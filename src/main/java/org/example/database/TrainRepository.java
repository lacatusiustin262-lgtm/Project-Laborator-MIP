package org.example.database;

import org.example.model.Station;
import org.example.model.Train;
import org.example.model.TrainStop;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

public class TrainRepository {

    public void save(Train train) throws SQLException {
        try (Connection c = DatabaseManager.getConnection()) {
            c.setAutoCommit(false);
            try {
                saveInTransaction(c, train);
                c.commit();
            } catch (SQLException e) {
                c.rollback();
                throw e;
            }
        }
    }

    public void saveInTransaction(Connection c, Train train) throws SQLException {
        String insertTrain = """
                INSERT INTO trains (id)
                VALUES (?)
                ON CONFLICT(id) DO NOTHING
                """;

        String deleteStops = """
                DELETE FROM train_stops
                WHERE train_id = ?
                """;

        String insertStop = """
                INSERT INTO train_stops
                (train_id, station_id, stop_order,
                 planned_arrival, planned_departure,
                 delay_minutes)
                VALUES (?, ?, ?, ?, ?, ?)
                """;

        try (PreparedStatement stmtTrain = c.prepareStatement(insertTrain);
             PreparedStatement stmtDel = c.prepareStatement(deleteStops);
             PreparedStatement stmtStop = c.prepareStatement(insertStop)) {

            stmtTrain.setString(1, train.getId());
            stmtTrain.executeUpdate();

            stmtDel.setString(1, train.getId());
            stmtDel.executeUpdate();

            int order = 0;
            for (TrainStop stop : train.getStops()) {
                stmtStop.setString(1, train.getId());
                stmtStop.setInt(2, stop.getStation().getId());
                stmtStop.setInt(3, order++);
                stmtStop.setString(4,
                        stop.getPlannedArrival() == null
                                ? null
                                : stop.getPlannedArrival().toString());
                stmtStop.setString(5,
                        stop.getPlannedDeparture() == null
                                ? null
                                : stop.getPlannedDeparture().toString());
                stmtStop.setInt(6, stop.getDelayMinutes());
                stmtStop.executeUpdate();
            }
        }
    }

    public Train findById(String trainId) throws SQLException {
        String sql = """
                SELECT
                    t.id AS train_id,
                    s.id AS station_id,
                    s.name AS station_name,
                    s.platform_count,
                    ts.planned_arrival,
                    ts.planned_departure,
                    ts.delay_minutes
                FROM trains t
                LEFT JOIN train_stops ts
                    ON t.id = ts.train_id
                LEFT JOIN stations s
                    ON ts.station_id = s.id
                WHERE t.id = ?
                ORDER BY ts.stop_order
                """;

        try (Connection connection = DatabaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setString(1, trainId);

            try (ResultSet result = statement.executeQuery()) {

                Train train = null;

                while (result.next()) {

                    if (train == null) {
                        train = new Train(result.getString("train_id"));
                    }

                    int stationId = result.getInt("station_id");

                    if (result.wasNull()) {
                        continue;
                    }

                    Station station = new Station(
                            stationId,
                            result.getString("station_name"),
                            result.getInt("platform_count"));

                    String arrival = result.getString("planned_arrival");
                    String departure = result.getString("planned_departure");

                    LocalTime plannedArrival =
                            arrival == null ? null : LocalTime.parse(arrival);

                    LocalTime plannedDeparture =
                            departure == null ? null : LocalTime.parse(departure);

                    TrainStop stop = new TrainStop(
                            station,
                            plannedArrival,
                            plannedDeparture);

                    stop.setDelayMinutes(result.getInt("delay_minutes"));

                    train.addStop(stop);
                }

                return train;
            }
        }
    }

    public void updateDelaysInTransaction(Connection c, Train train) throws SQLException {
        String sql = """
                UPDATE train_stops
                SET delay_minutes = ?
                WHERE train_id = ? AND stop_order = ?
                """;

        try (PreparedStatement statement = c.prepareStatement(sql)) {
            int order = 0;
            for (TrainStop stop : train.getStops()) {
                statement.setInt(1, stop.getDelayMinutes());
                statement.setString(2, train.getId());
                statement.setInt(3, order++);
                if (statement.executeUpdate() != 1) {
                    throw new SQLException("Oprirea trenului nu exista in baza de date");
                }
            }
        }
    }

    public void updateDelays(Train train) throws SQLException {
        try (Connection c = DatabaseManager.getConnection()) {
            c.setAutoCommit(false);
            try {
                updateDelaysInTransaction(c, train);
                c.commit();
            } catch (SQLException e) {
                c.rollback();
                throw e;
            }
        }
    }

    public List<Train> findAll() throws SQLException {
        List<Train> out = new ArrayList<>();
        try (Connection c = DatabaseManager.getConnection();
             PreparedStatement p = c.prepareStatement("SELECT id FROM trains ORDER BY id");
             ResultSet r = p.executeQuery()) {
            while (r.next()) {
                out.add(findById(r.getString(1)));
            }
        }
        return out;
    }

    public boolean delete(String id) throws SQLException {
        try (Connection c = DatabaseManager.getConnection()) {
            c.setAutoCommit(false);
            try (PreparedStatement stops = c.prepareStatement(
                    "DELETE FROM train_stops WHERE train_id=?");
                 PreparedStatement train = c.prepareStatement(
                     "DELETE FROM trains WHERE id=?")) {
                stops.setString(1, id);
                stops.executeUpdate();
                train.setString(1, id);
                int n = train.executeUpdate();
                c.commit();
                return n > 0;
            } catch (SQLException e) {
                c.rollback();
                throw e;
            }
        }
    }
}
