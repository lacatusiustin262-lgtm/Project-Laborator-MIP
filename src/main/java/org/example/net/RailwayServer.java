package org.example.net;

import org.example.model.Train;
import org.example.service.RailwayRepository;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class RailwayServer {
    private final int port;
    private final RailwayRepository repository;
    private final ExecutorService pool = Executors.newCachedThreadPool();

    public RailwayServer(int port, RailwayRepository repository) {
        this.port = port;
        this.repository = repository;
    }

    public void start() throws IOException {
        try (ServerSocket serverSocket = new ServerSocket(port)) {
            System.out.println("RailwayServer pornit pe portul " + port);
            while (true) {
                Socket clientSocket = serverSocket.accept();
                pool.submit(() -> handleClient(clientSocket));
            }
        }
    }

    private void handleClient(Socket socket) {
        try (socket;
             BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
             PrintWriter out = new PrintWriter(socket.getOutputStream(), true)) {

            out.println("Conectat la RailwayServer. Comenzi: TRAINS | CONFLICTS | DELAY <ID> <MIN> | EXIT");
            String line;
            while ((line = in.readLine()) != null) {
                String trimmed = line.trim();
                if (trimmed.equalsIgnoreCase("EXIT")) {
                    out.println("La revedere!");
                    break;
                } else if (trimmed.equalsIgnoreCase("TRAINS")) {
                    synchronized (repository) {
                        List<Train> trains = repository.getTrains();
                        out.println("Trenuri (" + trains.size() + "):");
                        for (Train t : trains) {
                            out.println(" - " + t.getId() + " [" + t.getType() + "] intarziere=" + t.getDelayMinutes() + "m");
                        }
                    }
                } else if (trimmed.equalsIgnoreCase("CONFLICTS")) {
                    synchronized (repository) {
                        List<String> conflicts = repository.detectPlatformConflicts();
                        if (conflicts.isEmpty()) {
                            out.println("Niciun conflict detectat.");
                        } else {
                            for (String c : conflicts) {
                                out.println("CONFLICT: " + c);
                            }
                        }
                    }
                } else if (trimmed.toUpperCase().startsWith("DELAY ")) {
                    String[] parts = trimmed.split("\\s+");
                    if (parts.length != 3) {
                        out.println("Sintaxa invalida. Foloseste: DELAY <ID> <MIN>");
                        continue;
                    }
                    String trainId = parts[1];
                    int mins = Integer.parseInt(parts[2]);
                    synchronized (repository) {
                        Optional<Train> opt = repository.findTrainById(trainId);
                        if (opt.isEmpty()) {
                            out.println("Trenul " + trainId + " nu a fost gasit.");
                        } else {
                            opt.get().addDelay(mins);
                            out.println("Intarziere +" + mins + "m aplicata trenului " + trainId);
                        }
                    }
                } else {
                    out.println("Comanda necunoscuta: " + trimmed);
                }
            }
        } catch (Exception e) {
            System.err.println("Eroare client: " + e.getMessage());
        }
    }
}