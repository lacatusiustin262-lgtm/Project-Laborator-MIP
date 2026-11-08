
package org.example.simulation;

import org.example.model.Train;
import org.example.model.TrainStop;

import java.time.LocalTime;
import java.util.List;

public class TrainValidator {

    public static void validate(Train train) {
        if (train == null) {
            throw new IllegalArgumentException("Trenul nu poate fi null");
        }

        List<TrainStop> stops = train.getStops();

        if (stops.size() < 2) {
            throw new IllegalArgumentException(
                    "Trenul trebuie sa aiba minimum doua opriri"
            );
        }

        LocalTime previousDeparture = null;

        for (int i = 0; i < stops.size(); i++) {
            TrainStop stop = stops.get(i);

            LocalTime arrival = stop.getPlannedArrival();
            LocalTime departure = stop.getPlannedDeparture();

            if (i == 0) {
                if (arrival != null || departure == null) {
                    throw new IllegalArgumentException(
                            "Prima oprire trebuie sa aiba doar plecare"
                    );
                }
            } else if (i == stops.size() - 1) {
                if (arrival == null || departure != null) {
                    throw new IllegalArgumentException(
                            "Ultima oprire trebuie sa aiba doar sosire"
                    );
                }
            } else {
                if (arrival == null || departure == null) {
                    throw new IllegalArgumentException(
                            "Opririle intermediare necesita sosire si plecare"
                    );
                }
            }

            if (arrival != null && previousDeparture != null
                    && !arrival.isAfter(previousDeparture)) {
                throw new IllegalArgumentException(
                        "Ora sosirii trebuie sa fie dupa plecarea anterioara"
                );
            }

            if (arrival != null && departure != null
                    && departure.isBefore(arrival)) {
                throw new IllegalArgumentException(
                        "Trenul nu poate pleca inainte de sosire"
                );
            }

            if (departure != null) {
                previousDeparture = departure;
            }
        }
    }
}
