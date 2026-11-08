package org.example.security;

import org.example.database.DatabaseManager;

import java.nio.charset.StandardCharsets;
import java.security.*;
import java.sql.*;
import java.util.*;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

public class AuthService {

    public enum Role {
        ADMIN,
        OPERATOR
    }

    private static String hash(String password, byte[] salt) {
        try {
            byte[] b = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                    .generateSecret(new PBEKeySpec(password.toCharArray(), salt, 120000, 256))
                    .getEncoded();
            return Base64.getEncoder().encodeToString(b);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    public void create(String username, String password, Role role) throws SQLException {
        if (!username.matches("[A-Za-z0-9_]{3,40}") || password.length() < 8) {
            throw new IllegalArgumentException("Utilizator invalid sau parola sub 8 caractere");
        }

        byte[] salt = new byte[16];
        new SecureRandom().nextBytes(salt);

        String stored = Base64.getEncoder().encodeToString(salt) + ":" + hash(password, salt);

        try (Connection c = DatabaseManager.getConnection();
             PreparedStatement p = c.prepareStatement("INSERT INTO users(username,password_hash,role) VALUES(?,?,?)")) {
            p.setString(1, username);
            p.setString(2, stored);
            p.setString(3, role.name());
            p.executeUpdate();
        }
    }

    public Role authenticate(String username, String password) throws SQLException {
        try (Connection c = DatabaseManager.getConnection();
             PreparedStatement p = c.prepareStatement("SELECT password_hash,role FROM users WHERE username=?")) {
            p.setString(1, username);
            try (ResultSet r = p.executeQuery()) {
                if (!r.next()) {
                    return null;
                }

                String[] parts = r.getString(1).split(":", 2);
                byte[] salt = Base64.getDecoder().decode(parts[0]);
                String attempt = hash(password, salt);

                if (!MessageDigest.isEqual(
                        attempt.getBytes(StandardCharsets.UTF_8),
                        parts[1].getBytes(StandardCharsets.UTF_8))) {
                    return null;
                }

                return Role.valueOf(r.getString(2));
            }
        }
    }

    public boolean hasUsers() throws SQLException {
        try (Connection c = DatabaseManager.getConnection();
             Statement s = c.createStatement();
             ResultSet r = s.executeQuery("SELECT 1 FROM users LIMIT 1")) {
            return r.next();
        }
    }
}
