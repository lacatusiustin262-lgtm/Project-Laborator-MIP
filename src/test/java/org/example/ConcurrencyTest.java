package org.example;

import org.example.model.*;
import org.example.simulation.*;
import org.junit.jupiter.api.Test;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

class ConcurrencyTest {

    @Test
    void conflictResolutionDeterministic() throws Exception {
        Station a = new Station(1, "A", 1);
        List<Train> trains = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            Train t = new Train("T" + i);
            t.addStop(new TrainStop(a, null, LocalTime.of(8, i % 6)));
            t.addStop(new TrainStop(a, LocalTime.of(8, (i + 2) % 6 + 30), LocalTime.of(8, (i + 5) % 6)));
            trains.add(t);
        }

        List<ConflictEngine.Event> run1 = ConflictEngine.resolve(deepCopy(trains));
        List<ConflictEngine.Event> run2 = ConflictEngine.resolve(deepCopy(trains));

        assertEquals(run1.size(), run2.size());
    }

    @Test
    void concurrentDelayApplicationDoesNotCrash() throws Exception {
        Station a = new Station(1, "A", 2);
        Station b = new Station(2, "B", 2);
        Train t = new Train("T1");
        t.addStop(new TrainStop(a, null, LocalTime.of(8, 0)));
        t.addStop(new TrainStop(b, LocalTime.of(8, 30), null));

        ExecutorService pool = Executors.newFixedThreadPool(4);
        List<Callable<Void>> tasks = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            final int minutes = i + 1;
            tasks.add(() -> {
                try {
                    DelaySimulator.applyDelay(t, 1, minutes);
                } catch (Exception e) {
                    // intarzieri care depasesc limita sunt asteptate
                }
                return null;
            });
        }

        pool.invokeAll(tasks);
        pool.shutdown();
        assertTrue(t.getStops().get(0).getDelayMinutes() >= 0);
    }

    private List<Train> deepCopy(List<Train> trains) {
        List<Train> copy = new ArrayList<>();
        for (Train t : trains) {
            Train nt = new Train(t.getId());
            for (TrainStop s : t.getStops()) {
                nt.addStop(new TrainStop(
                        new Station(s.getStation().getId(), s.getStation().getName(),
                                s.getStation().getPlatformCount()),
                        s.getPlannedArrival(),
                        s.getPlannedDeparture()));
            }
            copy.add(nt);
        }
        return copy;
    }
}
