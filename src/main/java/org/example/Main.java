package org.example;

import org.example.net.RailwayServer;
import org.example.service.RailwayRepository;

public class Main {
    public static void main(String[] args) {
        int port = 5555;
        String dbPath = "data/railway.db";
        RailwayRepository repository = new RailwayRepository(dbPath);

        try {
            repository.initializeFromClasspathIfEmpty("initial-data.json");
            System.out.println("Sistem initializat (baza de date SQLite: " + dbPath + ")");

            RailwayServer server = new RailwayServer(port, repository);
            server.start();
        } catch (Exception e) {
            System.err.println("Eroare la initializarea/pornirea aplicatiei: " + e.getMessage());
        }
    }
}
