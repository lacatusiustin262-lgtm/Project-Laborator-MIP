package org.example.server;

import org.example.database.DatabaseManager;
import org.example.importdata.JsonImporter;
import org.example.security.AuthService;

import java.net.*;
import java.nio.file.*;
import java.util.concurrent.*;

public class RailwayServer {

    public static void main(String[] args) throws Exception {
        DatabaseManager.initializeDatabase();

        if (Files.exists(Path.of("src/main/resources/initial-data.json"))) {
            System.out.println(new JsonImporter().importIfEmpty(
                    Path.of("src/main/resources/initial-data.json")));
        }

        AuthService auth = new AuthService();
        if (!auth.hasUsers()) {
            String admin = System.getenv("RAILWAY_ADMIN_PASSWORD");
            String operator = System.getenv("RAILWAY_OPERATOR_PASSWORD");

            if (admin == null || admin.length() < 8
                    || operator == null || operator.length() < 8) {
                System.err.println("La prima pornire seteaza RAILWAY_ADMIN_PASSWORD "
                        + "si RAILWAY_OPERATOR_PASSWORD (minimum 8 caractere)");
                return;
            }

            auth.create("admin", admin, AuthService.Role.ADMIN);
            auth.create("operator", operator, AuthService.Role.OPERATOR);
            System.out.println("Utilizatori initiali creati: admin, operator");
        }

        ExecutorService pool = Executors.newFixedThreadPool(10);
        try (ServerSocket server = new ServerSocket(5000, 50, InetAddress.getLoopbackAddress())) {
            System.out.println("Server TCP activ pe 127.0.0.1:5000");

            while (true) {
                Socket socket = server.accept();
                pool.execute(new ClientHandler(socket));
            }
        } finally {
            pool.shutdown();
        }
    }
}
