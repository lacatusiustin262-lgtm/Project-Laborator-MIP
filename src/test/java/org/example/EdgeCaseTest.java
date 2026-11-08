package org.example;

import org.example.model.*;
import org.example.simulation.*;
import org.junit.jupiter.api.Test;
import java.time.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class EdgeCaseTest {

    @Test
    void delayBeyondMidnightRejected() {
        Station a = new Station(1, "A", 1);
        Station b = new Station(2, "B", 1);
        Train t = new Train("T1");
        t.addStop(new TrainStop(a, null, LocalTime.of(23, 50)));
        t.addStop(new TrainStop(b, LocalTime.of(23, 59), null));

        // 23:59 + 1 minut = 00:00 (86400 secunde) -> depaseste limita
        assertThrows(IllegalArgumentException.class,
                () -> DelaySimulator.applyDelay(t, 2, 1));
    }

    @Test
    void delayBeyondMidnightOnDepartureRejected() {
        Station a = new Station(1, "A", 1);
        Station b = new Station(2, "B", 1);
        Train t = new Train("T1");
        t.addStop(new TrainStop(a, null, LocalTime.of(23, 59)));
        t.addStop(new TrainStop(b, LocalTime.of(23, 50), null));

        assertThrows(IllegalArgumentException.class,
                () -> DelaySimulator.applyDelay(t, 1, 1));
    }

    @Test
    void delayWithinSameDayAccepted() {
        Station a = new Station(1, "A", 1);
        Station b = new Station(2, "B", 1);
        Train t = new Train("T1");
        t.addStop(new TrainStop(a, null, LocalTime.of(10, 0)));
        t.addStop(new TrainStop(b, LocalTime.of(10, 30), null));
        assertDoesNotThrow(() -> DelaySimulator.applyDelay(t, 2, 15));
        assertEquals(LocalTime.of(10, 45), t.getStops().get(1).getEffectiveArrival());
    }

    @Test
    void negativeDelayRejected() {
        Station a = new Station(1, "A", 1);
        Station b = new Station(2, "B", 1);
        Train t = new Train("T1");
        t.addStop(new TrainStop(a, null, LocalTime.of(8, 0)));
        t.addStop(new TrainStop(b, LocalTime.of(9, 0), null));
        assertThrows(IllegalArgumentException.class,
                () -> DelaySimulator.applyDelay(t, 2, -5));
    }

    @Test
    void trainWithOneStopRejected() {
        Station a = new Station(1, "A", 1);
        Train t = new Train("T1");
        t.addStop(new TrainStop(a, null, LocalTime.of(8, 0)));
        assertThrows(IllegalArgumentException.class, () -> TrainValidator.validate(t));
    }

    @Test
    void firstStopWithArrivalRejected() {
        Station a = new Station(1, "A", 1);
        Station b = new Station(2, "B", 1);
        Train t = new Train("T1");
        t.addStop(new TrainStop(a, LocalTime.of(8, 0), LocalTime.of(8, 10)));
        t.addStop(new TrainStop(b, LocalTime.of(9, 0), null));
        assertThrows(IllegalArgumentException.class, () -> TrainValidator.validate(t));
    }

    @Test
    void lastStopWithDepartureRejected() {
        Station a = new Station(1, "A", 1);
        Station b = new Station(2, "B", 1);
        Train t = new Train("T1");
        t.addStop(new TrainStop(a, null, LocalTime.of(8, 0)));
        t.addStop(new TrainStop(b, LocalTime.of(9, 0), LocalTime.of(9, 10)));
        assertThrows(IllegalArgumentException.class, () -> TrainValidator.validate(t));
    }

    @Test
    void arrivalNotAfterPreviousDepartureRejected() {
        Station a = new Station(1, "A", 1);
        Station b = new Station(2, "B", 1);
        Station c = new Station(3, "C", 1);
        Train t = new Train("T1");
        t.addStop(new TrainStop(a, null, LocalTime.of(9, 0)));
        t.addStop(new TrainStop(b, LocalTime.of(8, 30), LocalTime.of(8, 40)));
        t.addStop(new TrainStop(c, LocalTime.of(9, 0), null));
        assertThrows(IllegalArgumentException.class, () -> TrainValidator.validate(t));
    }

    @Test
    void departureBeforeArrivalRejected() {
        Station a = new Station(1, "A", 1);
        Station b = new Station(2, "B", 1);
        Train t = new Train("T1");
        t.addStop(new TrainStop(a, null, LocalTime.of(8, 0)));
        t.addStop(new TrainStop(b, LocalTime.of(9, 0), LocalTime.of(8, 30)));
        assertThrows(IllegalArgumentException.class, () -> TrainValidator.validate(t));
    }

    @Test
    void nullTrainRejectedByValidator() {
        assertThrows(IllegalArgumentException.class,
                () -> TrainValidator.validate(null));
    }

    @Test
    void nullTrainRejectedByDelaySimulator() {
        assertThrows(IllegalArgumentException.class,
                () -> DelaySimulator.applyDelay(null, 1, 10));
    }
}
