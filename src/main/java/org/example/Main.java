package org.example;

import org.example.net.RailwayServer;
import org.example.service.RailwayRepository;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;

public class Main {
    public static void main(String[] args) throws Exception {
        RailwayRepository repository = new RailwayRepository();
        repository.loadFromClasspath("initial-data.json");

        System.out.println("Statii incarcate: " + repository.getStations().size());
        System.out.println("Trenuri incarcate: " + repository.getTrains().size());
        repository.detectPlatformConflicts().forEach(c -> System.out.println("[STARTUP] " + c));

        Thread serverThread = new Thread(() -> {
            try {
                new RailwayServer(5555, repository).start();
            } catch (Exception e) {
                e.printStackTrace();
            }
        });
        serverThread.setDaemon(true);
        serverThread.start();

        Thread.sleep(300);

        try (Socket socket = new Socket("localhost", 5555);
             BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
             PrintWriter out = new PrintWriter(socket.getOutputStream(), true)) {

            System.out.println("SERVER: " + in.readLine());
            out.println("TRAINS");
            readLines(in);

            out.println("CONFLICTS");
            readLines(in);

            out.println("EXIT");
            System.out.println("SERVER: " + in.readLine());
        }
    }

    private static void readLines(BufferedReader in) throws Exception {
        in.mark(1024);
        while (in.ready()) {
            System.out.println("SERVER: " + in.readLine());
        }
    }
}
