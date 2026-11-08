package org.example;

import org.example.model.*;
import org.example.simulation.*;
import org.junit.jupiter.api.Test;
import java.time.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class ConflictTest {

    @Test
    void conflictDetectedWhenCapacityExceeded() {
        Station a = new Station(1, "A", 1); // o singura linie
        Train t1 = new Train("T1");
        t1.addStop(new TrainStop(a, null, LocalTime.of(8, 0)));
        t1.addStop(new TrainStop(a, LocalTime.of(8, 10), LocalTime.of(8, 20)));

        Train t2 = new Train("T2");
        t2.addStop(new TrainStop(a, null, LocalTime.of(8, 5)));
        t2.addStop(new TrainStop(a, LocalTime.of(8, 15), LocalTime.of(8, 25)));

        List<StationConflict> conflicts = ConflictDetector.detect(List.of(t1, t2));
        assertFalse(conflicts.isEmpty());
        assertEquals(1, conflicts.get(0).getStationId());
    }

    @Test
    void noConflictWhenCapacitySufficient() {
        Station a = new Station(1, "A", 2); // doua linii
        Train t1 = new Train("T1");
        t1.addStop(new TrainStop(a, null, LocalTime.of(8, 0)));
        t1.addStop(new TrainStop(a, LocalTime.of(8, 10), LocalTime.of(8, 20)));

        Train t2 = new Train("T2");
        t2.addStop(new TrainStop(a, null, LocalTime.of(8, 5)));
        t2.addStop(new TrainStop(a, LocalTime.of(8, 15), LocalTime.of(8, 25)));

        List<StationConflict> conflicts = ConflictDetector.detect(List.of(t1, t2));
        assertTrue(conflicts.isEmpty());
    }

    @Test
    void noConflictForNonOverlappingTimes() {
        Station a = new Station(1, "A", 1);
        Train t1 = new Train("T1");
        t1.addStop(new TrainStop(a, null, LocalTime.of(8, 0)));
        t1.addStop(new TrainStop(a, LocalTime.of(8, 10), LocalTime.of(8, 20)));

        Train t2 = new Train("T2");
        t2.addStop(new TrainStop(a, null, LocalTime.of(8, 30)));
        t2.addStop(new TrainStop(a, LocalTime.of(8, 40), LocalTime.of(9, 0)));

        List<StationConflict> conflicts = ConflictDetector.detect(List.of(t1, t2));
        assertTrue(conflicts.isEmpty());
    }

    @Test
    void conflictResolutionAddsDelay() {
        Station a = new Station(1, "A", 1);
        Train t1 = new Train("T1");
        t1.addStop(new TrainStop(a, null, LocalTime.of(8, 0)));
        t1.addStop(new TrainStop(a, LocalTime.of(8, 10), LocalTime.of(8, 20)));

        Train t2 = new Train("T2");
        t2.addStop(new TrainStop(a, null, LocalTime.of(8, 5)));
        t2.addStop(new TrainStop(a, LocalTime.of(8, 15), LocalTime.of(8, 25)));

        List<ConflictEngine.Event> events = ConflictEngine.resolve(List.of(t1, t2));
        assertFalse(events.isEmpty());

        // cel putin unul din trenuri ar trebui sa aiba intarziere dupa rezolvare
        boolean anyDelayed = t1.getStops().stream()
                .anyMatch(s -> s.getDelayMinutes() > 0)
                || t2.getStops().stream()
                .anyMatch(s -> s.getDelayMinutes() > 0);
        assertTrue(anyDelayed);
    }
}
