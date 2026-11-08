
package org.example.simulation;

import org.example.model.Train;
import org.example.model.TrainStop;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class ConflictResolver {

    private record Occupancy(
            Train train,
            TrainStop stop,
            LocalTime arrival,
            LocalTime departure,
            int stationId,
            int capacity
    ) {}

    public static List<String> resolve(List<Train> trains) {

        List<String> history = new ArrayList<>();

        
        final int MAX_ITERATIONS = 10000;

        for (int iteration = 0;
             iteration < MAX_ITERATIONS;
             iteration++) {

            List<Occupancy> occupancies = new ArrayList<>();

            for (Train train : trains) {
                for (TrainStop stop : train.getStops()) {

                    LocalTime arrival = stop.getEffectiveArrival();
                    LocalTime departure = stop.getEffectiveDeparture();

                    if (arrival == null || departure == null) {
                        continue;
                    }

                    occupancies.add(new Occupancy(
                            train,
                            stop,
                            arrival,
                            departure,
                            stop.getStation().getId(),
                            stop.getStation().getPlatformCount()
                    ));
                }
            }

            occupancies.sort(
                    Comparator.comparing(Occupancy::arrival)
                            .thenComparing(o -> o.train().getId())
            );

            boolean changed = false;

            for (Occupancy current : occupancies) {

                List<Occupancy> active = new ArrayList<>();

                for (Occupancy other : occupancies) {

                    if (other == current) {
                        continue;
                    }

                    if (other.stationId() != current.stationId()) {
                        continue;
                    }

                    boolean overlap =
                            current.arrival().isBefore(other.departure())
                                    && other.arrival().isBefore(current.departure());

                    boolean hasPriority =
                            other.arrival().isBefore(current.arrival())
                                    || (other.arrival().equals(current.arrival())
                                    && other.train().getId()
                                    .compareTo(current.train().getId()) < 0);

                    if (overlap && hasPriority) {
                        active.add(other);
                    }
                }

                if (active.size() >= current.capacity()) {

                    LocalTime earliestRelease = active.stream()
                            .map(Occupancy::departure)
                            .min(LocalTime::compareTo)
                            .orElseThrow();

                    long delay = java.time.Duration.between(
                            current.arrival(),
                            earliestRelease
                    ).toMinutes();

                    if (delay <= 0) {
                        continue;
                    }

                    if (delay > Integer.MAX_VALUE) {
                        throw new IllegalStateException(
                                "Intarziere prea mare"
                        );
                    }

                    DelaySimulator.applyDelay(
                            current.train(),
                            current.stationId(),
                            (int) delay
                    );

                    history.add(
                            "Trenul " + current.train().getId()
                                    + " a primit " + delay
                                    + " minute intarziere in gara "
                                    + current.stationId()
                    );

                    changed = true;
                    break;
                }
            }

            if (!changed) {
                return history;
            }
        }

        throw new IllegalStateException(
                "Rezolvarea conflictelor a depasit limita de iteratii"
        );
    }
}
