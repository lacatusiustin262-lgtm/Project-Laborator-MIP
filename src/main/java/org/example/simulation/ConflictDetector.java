
package org.example.simulation;

import org.example.model.Train;
import org.example.model.TrainStop;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class ConflictDetector {

    private record Occupancy(
            int stationId,
            String trainId,
            LocalTime arrival,
            LocalTime departure,
            int capacity) {
    }

    public static List<StationConflict> detect(
            List<Train> trains) {

        List<Occupancy> occupancies = new ArrayList<>();

        for (Train train : trains) {
            for (TrainStop stop : train.getStops()) {

                LocalTime arrival = stop.getEffectiveArrival();
                LocalTime departure = stop.getEffectiveDeparture();

                
                
                if (arrival == null || departure == null) {
                    continue;
                }

                occupancies.add(new Occupancy(
                        stop.getStation().getId(),
                        train.getId(),
                        arrival,
                        departure,
                        stop.getStation().getPlatformCount()
                ));
            }
        }

        occupancies.sort(
                Comparator.comparingInt(Occupancy::stationId)
                        .thenComparing(Occupancy::arrival)
                        .thenComparing(Occupancy::trainId)
        );

        List<StationConflict> conflicts = new ArrayList<>();

        for (int i = 0; i < occupancies.size(); i++) {
            Occupancy first = occupancies.get(i);

            int simultaneous = 1;

            for (int j = 0; j < occupancies.size(); j++) {
                if (i == j) {
                    continue;
                }

                Occupancy second = occupancies.get(j);

                if (first.stationId() != second.stationId()) {
                    continue;
                }

                boolean overlap =
                        first.arrival().isBefore(second.departure())
                                && second.arrival().isBefore(first.departure());

                if (overlap) {
                    simultaneous++;
                }
            }

            if (simultaneous > first.capacity()) {
                for (int j = i + 1; j < occupancies.size(); j++) {
                    Occupancy second = occupancies.get(j);

                    if (first.stationId() != second.stationId()) {
                        continue;
                    }

                    boolean overlap =
                            first.arrival().isBefore(second.departure())
                                    && second.arrival().isBefore(first.departure());

                    if (overlap) {
                        conflicts.add(new StationConflict(
                                first.stationId(),
                                first.trainId(),
                                second.trainId(),
                                second.arrival().isAfter(first.arrival())
                                        ? second.arrival()
                                        : first.arrival()
                        ));
                    }
                }
            }
        }

        return conflicts;
    }
}
