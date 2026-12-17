package org.example.net;

import org.example.auth.AuthService;
import org.example.auth.UserAccount;
import org.example.model.DelayRecord;
import org.example.model.Station;
import org.example.model.Train;
import org.example.service.MarkdownReportGenerator;
import org.example.service.RailwayRepository;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class RailwayServer {
    private final int port;
    private final RailwayRepository repository;
    private final AuthService authService;
    private final MarkdownReportGenerator reportGenerator = new MarkdownReportGenerator();
    private final ExecutorService pool = Executors.newCachedThreadPool();

    public RailwayServer(int port, RailwayRepository repository) {
        this(port, repository, new AuthService());
    }

    public RailwayServer(int port, RailwayRepository repository, AuthService authService) {
        this.port = port;
        this.repository = repository;
        this.authService = authService;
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

            UserAccount currentUser = null;
            out.println("Conectat la RailwayServer. Autentifica-te cu: LOGIN <user> <parola> | EXIT");

            String line;
            while ((line = in.readLine()) != null) {
                String trimmed = line.trim();
                if (trimmed.isEmpty()) {
                    continue;
                }

                if (trimmed.equalsIgnoreCase("EXIT")) {
                    out.println("La revedere!");
                    break;
                }

                if (trimmed.toUpperCase().startsWith("LOGIN ")) {
                    String[] parts = trimmed.split("\\s+");
                    if (parts.length != 3) {
                        out.println("EROARE: Sintaxa corecta este LOGIN <user> <parola>");
                        continue;
                    }
                    Optional<UserAccount> userOpt = authService.authenticate(parts[1], parts[2]);
                    if (userOpt.isPresent()) {
                        currentUser = userOpt.get();
                        out.println("OK: Autentificat ca " + currentUser.getUsername() + " [rol=" + currentUser.getRole() + "]");
                    } else {
                        out.println("EROARE: Credentiale invalide.");
                    }
                    continue;
                }

                if (currentUser == null) {
                    out.println("EROARE: Trebuie sa fii autentificat. Foloseste: LOGIN <user> <parola>");
                    continue;
                }

                if (trimmed.equalsIgnoreCase("LOGOUT")) {
                    currentUser = null;
                    out.println("OK: Te-ai delogat.");
                    continue;
                }

                if (trimmed.equalsIgnoreCase("WHOAMI")) {
                    out.println("Utilizator: " + currentUser.getUsername() + " | Rol: " + currentUser.getRole());
                } else if (trimmed.equalsIgnoreCase("TRAINS")) {
                    if (!authService.canView(currentUser.getRole())) {
                        out.println("ACCES REFUZAT");
                        continue;
                    }
                    synchronized (repository) {
                        List<Train> trains = repository.getTrains();
                        out.println("Trenuri (" + trains.size() + "):");
                        for (Train t : trains) {
                            out.println(" - " + t.getId() + " [" + t.getType() + "] intarziere=" + t.getDelayMinutes() + "m");
                        }
                    }
                } else if (trimmed.equalsIgnoreCase("CONFLICTS")) {
                    if (!authService.canView(currentUser.getRole())) {
                        out.println("ACCES REFUZAT");
                        continue;
                    }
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
                } else if (trimmed.equalsIgnoreCase("CAPACITY")) {
                    if (!authService.canView(currentUser.getRole())) {
                        out.println("ACCES REFUZAT");
                        continue;
                    }
                    synchronized (repository) {
                        List<String> violations = repository.detectStationCapacityViolations();
                        if (violations.isEmpty()) {
                            out.println("Capacitatea garilor este respectata.");
                        } else {
                            for (String v : violations) {
                                out.println("CAPACITATE: " + v);
                            }
                        }
                    }
                } else if (trimmed.equalsIgnoreCase("RESOLVE_CONFLICTS")) {
                    if (!authService.isDispatcher(currentUser.getRole())) {
                        out.println("ACCES REFUZAT: Doar DISPATCHER poate rezolva conflictele.");
                        continue;
                    }
                    synchronized (repository) {
                        List<String> actions = repository.resolveConflictsByDelayPropagation(currentUser.getUsername());
                        try {
                            repository.persistToDatabase();
                        } catch (Exception ex) {
                            out.println("ATENTIE: Rezolvat in memorie, eroare DB: " + ex.getMessage());
                        }
                        if (actions.isEmpty()) {
                            out.println("Nu exista conflicte de rezolvat.");
                        } else {
                            for (String a : actions) {
                                out.println("OK: " + a);
                            }
                        }
                    }
                } else if (trimmed.equalsIgnoreCase("DELAY_HISTORY")) {
                    if (!authService.canView(currentUser.getRole())) {
                        out.println("ACCES REFUZAT");
                        continue;
                    }
                    synchronized (repository) {
                        List<DelayRecord> history = repository.getDelayHistory();
                        if (history.isEmpty()) {
                            out.println("Nu exista intarzieri inregistrate in istoric.");
                        } else {
                            out.println("Istoric intarzieri (" + history.size() + "):");
                            for (DelayRecord r : history) {
                                String st = r.getStationCode() != null ? " gara=" + r.getStationCode() : "";
                                out.println(" - [" + r.getTimestamp() + "] Tren " + r.getTrainId() + st +
                                        " +" + r.getAddedMinutes() + "m (total: " + r.getTotalDelayAfter() + "m)" +
                                        " de " + r.getActorUsername() + " (" + r.getNote() + ")");
                            }
                        }
                    }
                } else if (trimmed.toUpperCase().startsWith("DELAY ")) {
                    if (!authService.canModifyDelays(currentUser.getRole())) {
                        out.println("ACCES REFUZAT: Rolul " + currentUser.getRole() + " nu poate modifica intarzieri.");
                        continue;
                    }
                    String[] parts = trimmed.split("\\s+", 5);
                    if (parts.length < 4) {
                        out.println("EROARE: Sintaxa corecta este DELAY <GARA> <TREN> <MIN> [motiv]");
                        continue;
                    }
                    String stationCode = parts[1];
                    String trainId = parts[2];
                    int mins;
                    try {
                        mins = Integer.parseInt(parts[3]);
                    } catch (NumberFormatException ex) {
                        out.println("EROARE: Numarul de minute trebuie sa fie un intreg valid.");
                        continue;
                    }
                    String note = (parts.length == 5 && !parts[4].isBlank()) ? parts[4].trim() : "Comanda DELAY";

                    synchronized (repository) {
                        try {
                            List<String> warnings = repository.applyDelayAtStation(
                                    stationCode, trainId, mins, currentUser.getUsername(), note
                            );
                            repository.persistToDatabase();
                            out.println("OK: Intarziere +" + mins + "m aplicata in gara " + stationCode + " pentru trenul " + trainId);
                            for (String w : warnings) {
                                out.println("ATENTIE: " + w);
                            }
                            for (String c : repository.detectPlatformConflicts()) {
                                out.println("CONFLICT: " + c);
                            }
                        } catch (Exception ex) {
                            out.println("EROARE: " + ex.getMessage());
                        }
                    }
                } else if (trimmed.equalsIgnoreCase("STATIONS")) {
                    if (!authService.canView(currentUser.getRole())) {
                        out.println("ACCES REFUZAT");
                        continue;
                    }
                    synchronized (repository) {
                        List<Station> stations = repository.getStations();
                        out.println("Statii (" + stations.size() + "):");
                        for (Station s : stations) {
                            out.println(" - " + s.getCode() + " | " + s.getName() + " | linii=" + s.getPlatforms());
                        }
                    }
                } else if (trimmed.toUpperCase().startsWith("ADD_STATION ")) {
                    if (!authService.canModifyDelays(currentUser.getRole())) {
                        out.println("ACCES REFUZAT");
                        continue;
                    }
                    String[] parts = trimmed.split("\\s+", 4);
                    if (parts.length < 4) {
                        out.println("EROARE: Sintaxa este ADD_STATION <COD> <LINII> <NUME>");
                        continue;
                    }
                    try {
                        int platforms = Integer.parseInt(parts[2]);
                        synchronized (repository) {
                            repository.addStation(new Station(parts[1], parts[3], platforms));
                            repository.persistToDatabase();
                        }
                        out.println("OK: Statia " + parts[1] + " a fost adaugata.");
                    } catch (Exception ex) {
                        out.println("EROARE: " + ex.getMessage());
                    }
                } else if (trimmed.toUpperCase().startsWith("DEL_STATION ")) {
                    if (!authService.isDispatcher(currentUser.getRole())) {
                        out.println("ACCES REFUZAT: Doar DISPATCHER poate sterge statii.");
                        continue;
                    }
                    String[] parts = trimmed.split("\\s+");
                    if (parts.length != 2) {
                        out.println("EROARE: Sintaxa este DEL_STATION <COD>");
                        continue;
                    }
                    try {
                        synchronized (repository) {
                            boolean removed = repository.deleteStation(parts[1]);
                            if (removed) {
                                repository.persistToDatabase();
                            }
                            out.println(removed ? "OK: Statia " + parts[1] + " a fost stearsa." : "Statia nu a fost gasita.");
                        }
                    } catch (Exception ex) {
                        out.println("EROARE: " + ex.getMessage());
                    }
                } else if (trimmed.toUpperCase().startsWith("ADD_TRAIN ")) {
                    if (!authService.canModifyDelays(currentUser.getRole())) {
                        out.println("ACCES REFUZAT");
                        continue;
                    }
                    String[] parts = trimmed.split("\\s+", 5);
                    if (parts.length < 5) {
                        out.println("EROARE: Sintaxa este ADD_TRAIN <ID> <TIP> <DELAY_MIN> <NUME>");
                        continue;
                    }
                    try {
                        int delay = Integer.parseInt(parts[3]);
                        synchronized (repository) {
                            repository.addTrain(new Train(parts[1], parts[4], parts[2], delay, List.of()));
                            repository.persistToDatabase();
                        }
                        out.println("OK: Trenul " + parts[1] + " a fost adaugat.");
                    } catch (Exception ex) {
                        out.println("EROARE: " + ex.getMessage());
                    }
                } else if (trimmed.toUpperCase().startsWith("DEL_TRAIN ")) {
                    if (!authService.isDispatcher(currentUser.getRole())) {
                        out.println("ACCES REFUZAT: Doar DISPATCHER poate sterge trenuri.");
                        continue;
                    }
                    String[] parts = trimmed.split("\\s+");
                    if (parts.length != 2) {
                        out.println("EROARE: Sintaxa este DEL_TRAIN <ID>");
                        continue;
                    }
                    try {
                        synchronized (repository) {
                            boolean removed = repository.deleteTrain(parts[1]);
                            if (removed) {
                                repository.persistToDatabase();
                            }
                            out.println(removed ? "OK: Trenul " + parts[1] + " a fost sters." : "Trenul nu a fost gasit.");
                        }
                    } catch (Exception ex) {
                        out.println("EROARE: " + ex.getMessage());
                    }
                } else if (trimmed.toUpperCase().startsWith("REINIT")) {
                    if (!authService.isDispatcher(currentUser.getRole())) {
                        out.println("ACCES REFUZAT: Doar DISPATCHER poate reinitializa sistemul.");
                        continue;
                    }
                    boolean force = trimmed.toUpperCase().contains("FORCE");
                    synchronized (repository) {
                        try {
                            repository.reinitializeFromClasspath("initial-data.json", force);
                            out.println("OK: Sistem reinitializat din initial-data.json.");
                        } catch (Exception ex) {
                            out.println("EROARE: " + ex.getMessage());
                        }
                    }
                } else if (trimmed.toUpperCase().startsWith("SAVE")) {
                    if (!authService.canModifyDelays(currentUser.getRole())) {
                        out.println("ACCES REFUZAT");
                        continue;
                    }
                    String[] parts = trimmed.split("\\s+", 2);
                    String targetFile = (parts.length == 2 && !parts[1].isBlank())
                            ? parts[1].trim()
                            : "data/railway-data.json";
                    try {
                        synchronized (repository) {
                            repository.saveToFile(targetFile);
                        }
                        out.println("OK: Datele au fost salvate in JSON si in baza de date SQLite (" + targetFile + ")");
                    } catch (IOException ex) {
                        out.println("EROARE la salvare: " + ex.getMessage());
                    }
                } else if (trimmed.toUpperCase().startsWith("REPORT")) {
                    if (!authService.canView(currentUser.getRole())) {
                        out.println("ACCES REFUZAT");
                        continue;
                    }
                    String[] parts = trimmed.split("\\s+");
                    MarkdownReportGenerator.ReportScope scope = MarkdownReportGenerator.ReportScope.DAY;
                    String customPath = null;
                    for (int i = 1; i < parts.length; i++) {
                        if (parts[i].equalsIgnoreCase("WEEK")) {
                            scope = MarkdownReportGenerator.ReportScope.WEEK;
                        } else if (parts[i].equalsIgnoreCase("DAY")) {
                            scope = MarkdownReportGenerator.ReportScope.DAY;
                        } else {
                            customPath = parts[i];
                        }
                    }
                    try {
                        Path savedPath;
                        synchronized (repository) {
                            savedPath = reportGenerator.generateReport(repository, customPath, scope);
                        }
                        out.println("OK: Raport Markdown (" + scope + ") generat in " + savedPath);
                    } catch (IOException ex) {
                        out.println("EROARE la generarea raportului: " + ex.getMessage());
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