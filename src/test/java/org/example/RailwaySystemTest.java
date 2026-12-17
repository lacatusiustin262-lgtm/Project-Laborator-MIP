package org.example;

import org.example.auth.AuthService;
import org.example.auth.Role;
import org.example.model.Station;
import org.example.model.Train;
import org.example.model.TrainStop;
import org.example.net.RailwayServer;
import org.example.service.MarkdownReportGenerator;
import org.example.service.RailwayRepository;
import org.example.service.ScheduleCalculator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalTime;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.*;

class RailwaySystemTest {

    @TempDir
    Path tempDir;

    @Test
    void testAuthRolesAndPermissions() {
        AuthService auth = new AuthService();

        var viewer = auth.authenticate("viewer", "1234").orElseThrow();
        assertEquals(Role.VIEWER, viewer.getRole());
        assertTrue(auth.canView(viewer.getRole()));
        assertFalse(auth.canModifyDelays(viewer.getRole()));
        assertFalse(auth.isDispatcher(viewer.getRole()));

        var dispatcher = auth.authenticate("dispatcher", "1234").orElseThrow();
        assertEquals(Role.DISPATCHER, dispatcher.getRole());
        assertTrue(auth.canModifyDelays(dispatcher.getRole()));
        assertTrue(auth.isDispatcher(dispatcher.getRole()));
    }

    @Test
    void testScheduleCalculatorMidnightClamp() {
        ScheduleCalculator calc = new ScheduleCalculator();
        var normal = calc.computeEffectiveTime(LocalTime.of(10, 15), 20, true);
        assertEquals(LocalTime.of(10, 35), normal.effectiveTime());
        assertFalse(normal.crossesMidnight());

        var clamped = calc.computeEffectiveTime(LocalTime.of(23, 45), 30, true);
        assertEquals(LocalTime.of(23, 59), clamped.effectiveTime());
        assertTrue(clamped.crossesMidnight());
        assertTrue(clamped.clampedToEndOfDay());
    }

    @Test
    void testStationDelayValidationSqlitePersistenceAndConflictResolution() throws Exception {
        Path dbFile = tempDir.resolve("test-railway.db");
        RailwayRepository repo = new RailwayRepository(dbFile.toString());
        repo.attachDatabase(dbFile.toString());

        repo.addStation(new Station("BV", "Brasov", 2));
        repo.addStation(new Station("CJ", "Cluj", 2));

        Train irTrain = new Train("IR-100", "InterRegio", "IR", 0, List.of(
                new TrainStop("BV", LocalTime.of(12, 0), LocalTime.of(12, 5), 1),
                new TrainStop("CJ", LocalTime.of(14, 0), LocalTime.of(14, 5), 1)
        ));
        Train rTrain = new Train("R-200", "Regio", "R", 0, List.of(
                new TrainStop("BV", LocalTime.of(12, 10), LocalTime.of(12, 15), 1),
                new TrainStop("CJ", LocalTime.of(14, 15), LocalTime.of(14, 20), 1)
        ));
        repo.addTrain(irTrain);
        repo.addTrain(rTrain);

        assertThrows(IllegalArgumentException.class,
                () -> repo.applyDelayAtStation("CJ", "IR-100", 5, "operator", "Invalid"));

        repo.applyDelayAtStation("BV", "IR-100", 15, "operator", "Lucrari");
        assertEquals(15, repo.findTrainById("IR-100").orElseThrow().getDelayMinutes());

        assertFalse(repo.detectPlatformConflicts().isEmpty());
        repo.resolveConflictsByDelayPropagation("dispatcher");
        assertTrue(repo.detectPlatformConflicts().isEmpty());

        repo.persistToDatabase();

        RailwayRepository reloaded = new RailwayRepository(dbFile.toString());
        reloaded.loadFromDatabase();
        assertEquals(2, reloaded.getStations().size());
        assertEquals(2, reloaded.getTrains().size());
        assertFalse(reloaded.getDelayHistory().isEmpty());

        Path reportPath = tempDir.resolve("report-week.md");
        new MarkdownReportGenerator().generateReport(reloaded, reportPath.toString(), MarkdownReportGenerator.ReportScope.WEEK);
        assertTrue(Files.exists(reportPath));
        assertTrue(Files.readString(reportPath).contains("Indicatori sintetici"));
    }

    @Test
    void testConcurrentDelayUpdates() throws Exception {
        Path dbFile = tempDir.resolve("concurrent.db");
        RailwayRepository repo = new RailwayRepository(dbFile.toString());
        repo.attachDatabase(dbFile.toString());
        repo.addStation(new Station("B", "Bucuresti Nord", 3));
        repo.addTrain(new Train("IR-500", "Rapid", "IR", 0, List.of(
                new TrainStop("B", LocalTime.of(8, 0), LocalTime.of(8, 5), 1)
        )));

        ExecutorService pool = Executors.newFixedThreadPool(4);
        List<Callable<Void>> tasks = List.of(
                () -> { synchronized (repo) { repo.applyDelayAtStation("B", "IR-500", 5, "op1", "t1"); } return null; },
                () -> { synchronized (repo) { repo.applyDelayAtStation("B", "IR-500", 5, "op2", "t2"); } return null; },
                () -> { synchronized (repo) { repo.applyDelayAtStation("B", "IR-500", 5, "op3", "t3"); } return null; },
                () -> { synchronized (repo) { repo.applyDelayAtStation("B", "IR-500", 5, "op4", "t4"); } return null; }
        );
        for (Future<Void> f : pool.invokeAll(tasks)) {
            f.get();
        }
        pool.shutdown();

        assertEquals(20, repo.findTrainById("IR-500").orElseThrow().getDelayMinutes());
        assertEquals(4, repo.getDelayHistory().size());
    }

    @Test
    void testJsonImportValidationRejectsInvalidData() throws Exception {
        Path dbFile = tempDir.resolve("json-validation.db");
        RailwayRepository repo = new RailwayRepository(dbFile.toString());

        String duplicateStationJson = """
                {
                  "stations": [
                    { "code": "BUC", "name": "Bucuresti Nord", "platforms": 2 },
                    { "code": "BUC", "name": "Bucuresti Basarab", "platforms": 1 }
                  ],
                  "trains": []
                }
                """;
        Path badStationsFile = tempDir.resolve("dup-stations.json");
        Files.writeString(badStationsFile, duplicateStationJson);
        assertThrows(IllegalArgumentException.class, () -> repo.loadFromFile(badStationsFile.toString()));

        String unknownStationOnRouteJson = """
                {
                  "stations": [
                    { "code": "BUC", "name": "Bucuresti Nord", "platforms": 2 }
                  ],
                  "trains": [
                    {
                      "id": "IR-10",
                      "name": "Rapid",
                      "type": "IR",
                      "delayMinutes": 0,
                      "route": [
                        {
                          "stationCode": "BUC",
                          "arrivalTime": "08:00:00",
                          "departureTime": "08:05:00",
                          "platformAssigned": 1
                        },
                        {
                          "stationCode": "CLJ",
                          "arrivalTime": "14:00:00",
                          "departureTime": "14:05:00",
                          "platformAssigned": 1
                        }
                      ]
                    }
                  ]
                }
                """;
        Path badRouteFile = tempDir.resolve("bad-route.json");
        Files.writeString(badRouteFile, unknownStationOnRouteJson);
        assertThrows(IllegalArgumentException.class, () -> repo.loadFromFile(badRouteFile.toString()));
    }

    @Test
    void testCrudOperationsAndStationDeletionGuard() throws Exception {
        Path dbFile = tempDir.resolve("crud.db");
        RailwayRepository repo = new RailwayRepository(dbFile.toString());
        repo.attachDatabase(dbFile.toString());

        repo.addStation(new Station("PLZ", "Ploiesti Vest", 2));
        repo.addStation(new Station("CMP", "Campina", 2));
        assertTrue(repo.updateStation("PLZ", "Ploiesti Vest Actualizat", 3));
        assertEquals("Ploiesti Vest Actualizat", repo.findStationByCode("PLZ").orElseThrow().getName());

        repo.addTrain(new Train("R-404", "Regio", "R", 0, List.of(
                new TrainStop("PLZ", LocalTime.of(9, 0), LocalTime.of(9, 5), 1),
                new TrainStop("CMP", LocalTime.of(9, 30), LocalTime.of(9, 35), 1)
        )));

        assertThrows(IllegalStateException.class, () -> repo.deleteStation("PLZ"));
        assertTrue(repo.deleteTrain("R-404"));
        assertTrue(repo.deleteStation("PLZ"));
        assertTrue(repo.findStationByCode("PLZ").isEmpty());
    }

    @Test
    void testEndOfDayBoundaryWarningInRepository() throws Exception {
        Path dbFile = tempDir.resolve("midnight.db");
        RailwayRepository repo = new RailwayRepository(dbFile.toString());
        repo.attachDatabase(dbFile.toString());

        repo.addStation(new Station("IS", "Iasi", 2));
        repo.addTrain(new Train("IR-999", "Nocturn", "IR", 0, List.of(
                new TrainStop("IS", LocalTime.of(23, 40), LocalTime.of(23, 50), 1)
        )));

        List<String> warnings = repo.applyDelayAtStation("IS", "IR-999", 30, "operator", "Intarziere mare");
        assertFalse(warnings.isEmpty());
        assertTrue(warnings.get(0).contains("23:59"));
    }

    @Test
    void testSocketClientServerProtocolAuthAndInvalidCommand() throws Exception {
        Path dbFile = tempDir.resolve("socket.db");
        RailwayRepository repo = new RailwayRepository(dbFile.toString());
        repo.attachDatabase(dbFile.toString());
        repo.addStation(new Station("SB", "Sibiu", 2));
        repo.addTrain(new Train("R-707", "Regio", "R", 0, List.of(
                new TrainStop("SB", LocalTime.of(10, 0), LocalTime.of(10, 5), 1)
        )));

        int port;
        try (ServerSocket ss = new ServerSocket(0)) {
            port = ss.getLocalPort();
        }

        RailwayServer server = new RailwayServer(port, repo);
        Thread serverThread = new Thread(() -> {
            try {
                server.start();
            } catch (Exception ignored) {
            }
        });
        serverThread.setDaemon(true);
        serverThread.start();

        Thread.sleep(150);

        try (Socket socket = new Socket("127.0.0.1", port);
             BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
             PrintWriter out = new PrintWriter(socket.getOutputStream(), true)) {

            assertTrue(in.readLine().contains("Conectat"));

            out.println("TRAINS");
            assertTrue(in.readLine().startsWith("EROARE:"));

            out.println("LOGIN viewer 1234");
            assertTrue(in.readLine().startsWith("OK:"));

            out.println("DELAY SB R-707 5");
            assertTrue(in.readLine().startsWith("ACCES REFUZAT"));

            out.println("COMANDA_INEXISTENTA");
            assertTrue(in.readLine().startsWith("Comanda necunoscuta"));

            out.println("EXIT");
            assertEquals("La revedere!", in.readLine());
        }
    }
}