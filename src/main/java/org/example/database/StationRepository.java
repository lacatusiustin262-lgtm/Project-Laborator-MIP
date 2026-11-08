package org.example.database;

import org.example.model.Station;

import java.sql.*;
import java.util.*;

public class StationRepository {

    public void save(Station st) throws SQLException {
        try (Connection c = DatabaseManager.getConnection();
             PreparedStatement p = c.prepareStatement(
                     "INSERT INTO stations(id,name,platform_count) VALUES(?,?,?) "
                             + "ON CONFLICT(id) DO UPDATE SET "
                             + "name=excluded.name,platform_count=excluded.platform_count")) {
            p.setInt(1, st.getId());
            p.setString(2, st.getName());
            p.setInt(3, st.getPlatformCount());
            p.executeUpdate();
        }
    }

    public void saveInTransaction(Connection c, Station st) throws SQLException {
        try (PreparedStatement p = c.prepareStatement(
                "INSERT INTO stations(id,name,platform_count) VALUES(?,?,?) "
                        + "ON CONFLICT(id) DO UPDATE SET "
                        + "name=excluded.name,platform_count=excluded.platform_count")) {
            p.setInt(1, st.getId());
            p.setString(2, st.getName());
            p.setInt(3, st.getPlatformCount());
            p.executeUpdate();
        }
    }

    public List<Station> findAll() throws SQLException {
        List<Station> out = new ArrayList<>();
        try (Connection c = DatabaseManager.getConnection();
             Statement s = c.createStatement();
             ResultSet r = s.executeQuery("SELECT id,name,platform_count FROM stations ORDER BY id")) {
            while (r.next()) {
                out.add(new Station(
                        r.getInt(1),
                        r.getString(2),
                        r.getInt(3)));
            }
        }
        return out;
    }

    public Station findById(int id) throws SQLException {
        try (Connection c = DatabaseManager.getConnection();
             PreparedStatement p = c.prepareStatement(
                     "SELECT id,name,platform_count FROM stations WHERE id=?")) {
            p.setInt(1, id);
            try (ResultSet r = p.executeQuery()) {
                if (r.next()) {
                    return new Station(
                            r.getInt(1),
                            r.getString(2),
                            r.getInt(3));
                }
                return null;
            }
        }
    }

    public boolean delete(int id) throws SQLException {
        try (Connection c = DatabaseManager.getConnection();
             PreparedStatement p = c.prepareStatement("DELETE FROM stations WHERE id=?")) {
            p.setInt(1, id);
            return p.executeUpdate() > 0;
        }
    }
}
