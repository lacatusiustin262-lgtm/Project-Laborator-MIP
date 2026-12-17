package org.example;

import org.example.auth.AuthService;
import org.example.auth.Role;
import org.example.model.Station;
import org.example.model.Train;
import org.example.model.TrainStop;
import org.example.service.MarkdownReportGenerator;
import org.example.service.RailwayRepository;
import org.example.service.ScheduleCalculator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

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
                new TrainStop("BV", null, LocalTime.of(12, 0), 1),
                new TrainStop("CJ", LocalTime.of(14, 0), null, 1)
        ));
        Train rTrain = new Train("R-200", "Regio", "R", 0, List.of(
                new TrainStop("BV", null, LocalTime.of(12, 10), 1),
                new TrainStop("CJ", LocalTime.of(14, 15), null, 1)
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
                new TrainStop("B", null, LocalTime.of(8, 0), 1)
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
}