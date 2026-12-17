package org.example.db;

import org.example.model.DelayRecord;
import org.example.model.Station;
import org.example.model.Train;
import org.example.model.TrainStop;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class SqliteDatabaseManager {
    private final String jdbcUrl;

    public SqliteDatabaseManager(String dbFilePath) {
        String resolved = (dbFilePath == null || dbFilePath.isBlank())
                ? "data/railway.db"
                : dbFilePath.trim();
        try {
            Path path = Path.of(resolved);
            Path parent = path.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
        } catch (Exception ignored) {
        }
        this.jdbcUrl = "jdbc:sqlite:" + resolved;
    }

    public Connection getConnection() throws SQLException {
        Connection conn = DriverManager.getConnection(jdbcUrl);
        try (Statement st = conn.createStatement()) {
            st.execute("PRAGMA foreign_keys = ON;");
        }
        return conn;
    }

    public void initializeSchema() throws SQLException {
        String createStations = """
                CREATE TABLE IF NOT EXISTS stations (
                    code TEXT PRIMARY KEY,
                    name TEXT NOT NULL,
                    platforms INTEGER NOT NULL CHECK(platforms > 0)
                );
                """;

        String createTrains = """
                CREATE TABLE IF NOT EXISTS trains (
                    id TEXT PRIMARY KEY,
                    name TEXT NOT NULL,
                    type TEXT NOT NULL,
                    delay_minutes INTEGER NOT NULL DEFAULT 0 CHECK(delay_minutes >= 0)
                );
                """;

        String createStops = """
                CREATE TABLE IF NOT EXISTS train_stops (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    train_id TEXT NOT NULL,
                    stop_order INTEGER NOT NULL,
                    station_code TEXT NOT NULL,
                    arrival_time TEXT,
                    departure_time TEXT,
                    platform_assigned INTEGER NOT NULL CHECK(platform_assigned > 0),
                    UNIQUE(train_id, stop_order),
                    FOREIGN KEY(train_id) REFERENCES trains(id) ON DELETE CASCADE,
                    FOREIGN KEY(station_code) REFERENCES stations(code) ON DELETE RESTRICT
                );
                """;

        String createDelayHistory = """
                CREATE TABLE IF NOT EXISTS delay_history (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    train_id TEXT NOT NULL,
                    station_code TEXT,
                    added_minutes INTEGER NOT NULL,
                    total_delay_after INTEGER NOT NULL,
                    recorded_at TEXT NOT NULL,
                    actor_username TEXT NOT NULL,
                    note TEXT NOT NULL,
                    FOREIGN KEY(train_id) REFERENCES trains(id) ON DELETE CASCADE
                );
                """;

        try (Connection conn = getConnection();
             Statement st = conn.createStatement()) {
            st.execute(createStations);
            st.execute(createTrains);
            st.execute(createStops);
            st.execute(createDelayHistory);
        }
    }

    public boolean hasAnyData() throws SQLException {
        try (Connection conn = getConnection();
             Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT (SELECT COUNT(*) FROM stations) + (SELECT COUNT(*) FROM trains) AS total")) {
            return rs.next() && rs.getInt("total") > 0;
        }
    }

    public synchronized void saveSnapshot(
            List<Station> stations,
            List<Train> trains,
            List<DelayRecord> history
    ) throws SQLException {
        initializeSchema();
        try (Connection conn = getConnection()) {
            conn.setAutoCommit(false);
            try {
                try (Statement st = conn.createStatement()) {
                    st.execute("DELETE FROM delay_history;");
                    st.execute("DELETE FROM train_stops;");
                    st.execute("DELETE FROM trains;");
                    st.execute("DELETE FROM stations;");
                }

                String insertStation = "INSERT INTO stations(code, name, platforms) VALUES (?, ?, ?)";
                try (PreparedStatement ps = conn.prepareStatement(insertStation)) {
                    for (Station s : stations) {
                        ps.setString(1, s.getCode());
                        ps.setString(2, s.getName());
                        ps.setInt(3, s.getPlatforms());
                        ps.addBatch();
                    }
                    ps.executeBatch();
                }

                String insertTrain = "INSERT INTO trains(id, name, type, delay_minutes) VALUES (?, ?, ?, ?)";
                String insertStop = """
                        INSERT INTO train_stops(train_id, stop_order, station_code, arrival_time, departure_time, platform_assigned)
                        VALUES (?, ?, ?, ?, ?, ?)
                        """;
                try (PreparedStatement psTrain = conn.prepareStatement(insertTrain);
                     PreparedStatement psStop = conn.prepareStatement(insertStop)) {
                    for (Train t : trains) {
                        psTrain.setString(1, t.getId());
                        psTrain.setString(2, t.getName());
                        psTrain.setString(3, t.getType());
                        psTrain.setInt(4, t.getDelayMinutes());
                        psTrain.addBatch();

                        List<TrainStop> route = t.getRoute();
                        for (int i = 0; i < route.size(); i++) {
                            TrainStop stop = route.get(i);
                            psStop.setString(1, t.getId());
                            psStop.setInt(2, i + 1);
                            psStop.setString(3, stop.getStationCode());
                            psStop.setString(4, stop.getArrivalTime() != null ? stop.getArrivalTime().toString() : null);
                            psStop.setString(5, stop.getDepartureTime() != null ? stop.getDepartureTime().toString() : null);
                            psStop.setInt(6, stop.getPlatformAssigned());
                            psStop.addBatch();
                        }
                    }
                    psTrain.executeBatch();
                    psStop.executeBatch();
                }

                String insertHistory = """
                        INSERT INTO delay_history(train_id, station_code, added_minutes, total_delay_after, recorded_at, actor_username, note)
                        VALUES (?, ?, ?, ?, ?, ?, ?)
                        """;
                try (PreparedStatement psHist = conn.prepareStatement(insertHistory)) {
                    for (DelayRecord r : history) {
                        psHist.setString(1, r.getTrainId());
                        psHist.setString(2, r.getStationCode());
                        psHist.setInt(3, r.getAddedMinutes());
                        psHist.setInt(4, r.getTotalDelayAfter());
                        psHist.setString(5, r.getTimestamp() != null ? r.getTimestamp().toString() : LocalDateTime.now().toString());
                        psHist.setString(6, r.getActorUsername());
                        psHist.setString(7, r.getNote());
                        psHist.addBatch();
                    }
                    psHist.executeBatch();
                }

                conn.commit();
            } catch (SQLException ex) {
                conn.rollback();
                throw ex;
            } finally {
                conn.setAutoCommit(true);
            }
        }
    }

    public record LoadedState(List<Station> stations, List<Train> trains, List<DelayRecord> history) {}

    public synchronized LoadedState loadSnapshot() throws SQLException {
        initializeSchema();
        List<Station> stations = new ArrayList<>();
        Map<String, TrainBuilder> trainMap = new LinkedHashMap<>();
        List<DelayRecord> history = new ArrayList<>();

        try (Connection conn = getConnection()) {
            try (Statement st = conn.createStatement();
                 ResultSet rs = st.executeQuery("SELECT code, name, platforms FROM stations ORDER BY code")) {
                while (rs.next()) {
                    stations.add(new Station(
                            rs.getString("code"),
                            rs.getString("name"),
                            rs.getInt("platforms")
                    ));
                }
            }

            try (Statement st = conn.createStatement();
                 ResultSet rs = st.executeQuery("SELECT id, name, type, delay_minutes FROM trains ORDER BY id")) {
                while (rs.next()) {
                    TrainBuilder tb = new TrainBuilder(
                            rs.getString("id"),
                            rs.getString("name"),
                            rs.getString("type"),
                            rs.getInt("delay_minutes")
                    );
                    trainMap.put(tb.id, tb);
                }
            }

            try (Statement st = conn.createStatement();
                 ResultSet rs = st.executeQuery("""
                         SELECT train_id, stop_order, station_code, arrival_time, departure_time, platform_assigned
                         FROM train_stops
                         ORDER BY train_id, stop_order
                         """)) {
                while (rs.next()) {
                    String trainId = rs.getString("train_id");
                    TrainBuilder tb = trainMap.get(trainId);
                    if (tb != null) {
                        String arrStr = rs.getString("arrival_time");
                        String depStr = rs.getString("departure_time");
                        LocalTime arr = (arrStr != null && !arrStr.isBlank()) ? LocalTime.parse(arrStr) : null;
                        LocalTime dep = (depStr != null && !depStr.isBlank()) ? LocalTime.parse(depStr) : null;
                        tb.stops.add(new TrainStop(
                                rs.getString("station_code"),
                                arr,
                                dep,
                                rs.getInt("platform_assigned")
                        ));
                    }
                }
            }

            try (Statement st = conn.createStatement();
                 ResultSet rs = st.executeQuery("""
                         SELECT train_id, station_code, added_minutes, total_delay_after, recorded_at, actor_username, note
                         FROM delay_history
                         ORDER BY id
                         """)) {
                while (rs.next()) {
                    String tsStr = rs.getString("recorded_at");
                    LocalDateTime ts = (tsStr != null && !tsStr.isBlank())
                            ? LocalDateTime.parse(tsStr)
                            : LocalDateTime.now();
                    history.add(new DelayRecord(
                            rs.getString("train_id"),
                            rs.getString("station_code"),
                            rs.getInt("added_minutes"),
                            rs.getInt("total_delay_after"),
                            ts,
                            rs.getString("actor_username"),
                            rs.getString("note")
                    ));
                }
            }
        }

        List<Train> trains = new ArrayList<>();
        for (TrainBuilder tb : trainMap.values()) {
            trains.add(new Train(tb.id, tb.name, tb.type, tb.delayMinutes, tb.stops));
        }
        return new LoadedState(stations, trains, history);
    }

    private static class TrainBuilder {
        final String id;
        final String name;
        final String type;
        final int delayMinutes;
        final List<TrainStop> stops = new ArrayList<>();

        TrainBuilder(String id, String name, String type, int delayMinutes) {
            this.id = id;
            this.name = name;
            this.type = type;
            this.delayMinutes = delayMinutes;
        }
    }
}