package org.example.database;

import java.sql.*;

public final class DatabaseManager {

    private static final String URL = "jdbc:sqlite:" + System.getProperty("railway.db", "railway.db");

    private DatabaseManager() {
    }

    public static Connection getConnection() throws SQLException {
        Connection c = DriverManager.getConnection(URL);
        try (Statement s = c.createStatement()) {
            s.execute("PRAGMA foreign_keys=ON");
            s.execute("PRAGMA busy_timeout=5000");
        }
        return c;
    }

    public static void initializeDatabase() throws SQLException {
        try (Connection c = getConnection(); Statement s = c.createStatement()) {
            s.execute("CREATE TABLE IF NOT EXISTS stations(id INTEGER PRIMARY KEY,name TEXT NOT NULL,platform_count INTEGER NOT NULL CHECK(platform_count>0))");
            s.execute("CREATE TABLE IF NOT EXISTS trains(id TEXT PRIMARY KEY)");
            s.execute("CREATE TABLE IF NOT EXISTS train_stops(id INTEGER PRIMARY KEY AUTOINCREMENT,train_id TEXT NOT NULL REFERENCES trains(id),station_id INTEGER NOT NULL REFERENCES stations(id),stop_order INTEGER NOT NULL,planned_arrival TEXT,planned_departure TEXT,delay_minutes INTEGER NOT NULL DEFAULT 0 CHECK(delay_minutes>=0),UNIQUE(train_id,stop_order))");
            s.execute("CREATE TABLE IF NOT EXISTS users(username TEXT PRIMARY KEY,password_hash TEXT NOT NULL,role TEXT NOT NULL CHECK(role IN ('ADMIN','OPERATOR')))");
            s.execute("CREATE TABLE IF NOT EXISTS conflict_log(id INTEGER PRIMARY KEY AUTOINCREMENT,created_at TEXT NOT NULL,station_id INTEGER NOT NULL,train_id TEXT NOT NULL,delay_added INTEGER NOT NULL,details TEXT NOT NULL)");
        }
    }
}
