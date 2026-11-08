package org.example.simulation;






import org.example.model.*;import java.time.*;import java.util.*;

/**
 * Planificare pe intervale [sosire, plecare).
 * Rezolv conflicturile respectand capacitatea garilor.
 */
public final class ConflictEngine {
    private ConflictEngine() {}

    public record Event(int stationId, String trainId, int addedMinutes, String description) {}

    private record Slot(Train train, TrainStop stop, int start, int end, int stationId, int capacity) {}

    private static int min(LocalTime t) {
        return t.toSecondOfDay() / 60;
    }

    private static List<Slot> buildSlots(List<Train> trains) {
        List<Slot> out = new ArrayList<>();
        for (Train t : trains) {
            for (TrainStop s : t.getStops()) {
                LocalTime a = s.getEffectiveArrival();
                LocalTime d = s.getEffectiveDeparture();
                int start = a == null ? min(d) : min(a);
                int end = d == null ? min(a) + 1 : min(d);
                if (end == start) end++; 
                out.add(new Slot(t, s, start, end, s.getStation().getId(), s.getStation().getPlatformCount()));
            }
        }
        return out;
    }

    public static List<Event> resolve(List<Train> trains) {
        List<Event> events = new ArrayList<>();

        
        for (int attempt = 0; attempt < 10000; attempt++) {
            List<Slot> all = buildSlots(trains);

            Map<Integer, List<Slot>> byStation = new HashMap<>();
            for (Slot s : all) {
                byStation.computeIfAbsent(s.stationId(), k -> new ArrayList<>()).add(s);
            }

            boolean changed = false;

            for (Map.Entry<Integer, List<Slot>> entry : byStation.entrySet()) {
                int stationId = entry.getKey();
                List<Slot> stationSlots = entry.getValue();
                int capacity = stationSlots.get(0).capacity();

                stationSlots.sort(Comparator.comparingInt(Slot::start)
                        .thenComparing(s -> s.train().getId()));

                
                int[] timeline = new int[1441];

                for (Slot current : stationSlots) {
                    int duration = current.end() - current.start();
                    int candidate = current.start();

                    while (true) {
                        if (candidate + duration > 1440) {
                            throw new IllegalStateException(
                                    "Conflict imposibil de rezolvat in aceeasi zi pentru gara " + stationId
                            );
                        }

                        boolean fits = true;
                        for (int m = candidate; m < candidate + duration; m++) {
                            if (timeline[m] >= capacity) {
                                fits = false;
                                break;
                            }
                        }

                        if (fits) {
                            for (int m = candidate; m < candidate + duration; m++) {
                                timeline[m]++;
                            }
                            break;
                        }

                        int nextFree = candidate + 1;
                        while (nextFree < 1440 && timeline[nextFree] >= capacity) {
                            nextFree++;
                        }
                        if (nextFree >= 1440) {
                            throw new IllegalStateException(
                                    "Nu exista spatiu liber in gara " + stationId + " astazi"
                            );
                        }
                        candidate = nextFree;
                    }

                    if (candidate > current.start()) {
                        int added = candidate - current.start();
                        DelaySimulator.applyDelay(current.train(), stationId, added);
                        events.add(new Event(stationId, current.train().getId(), added,
                                "Asteptare linie libera (capacitate: " + capacity + ")"));
                        changed = true;

                        Arrays.fill(timeline, 0);
                        for (Slot s : stationSlots) {
                            int st = s.start();
                            if (s == current) st = candidate;
                            int en = st + (s.end() - s.start());
                            for (int m = st; m < en && m < 1440; m++) timeline[m]++;
                        }
                        break;
                    } else {
                        for (int m = candidate; m < candidate + duration; m++) {
                            timeline[m]++;
                        }
                    }
                }

                if (changed) break;
            }

            if (!changed) {
                return events;
            }
        }

        throw new IllegalStateException("Prea multe iteratii la rezolvarea conflictelor");
    }
}
