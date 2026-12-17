package org.example.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.example.db.SqliteDatabaseManager;
import org.example.model.DelayRecord;
import org.example.model.Station;
import org.example.model.Train;
import org.example.model.TrainStop;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public class RailwayRepository {
    private static class Dataset {
        public List<Station> stations = new ArrayList<>();
        public List<Train> trains = new ArrayList<>();
    }

    private final List<Station> stations = new ArrayList<>();
    private final List<Train> trains = new ArrayList<>();
    private final List<DelayRecord> delayHistory = new ArrayList<>();
    private final ObjectMapper mapper;
    private final ScheduleCalculator scheduleCalculator = new ScheduleCalculator();
    private SqliteDatabaseManager dbManager;

    public RailwayRepository() {
        this("data/railway.db");
    }

    public RailwayRepository(String dbFilePath) {
        this.mapper = new ObjectMapper();
        this.mapper.registerModule(new JavaTimeModule());
        this.mapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        this.mapper.enable(SerializationFeature.INDENT_OUTPUT);
        if (dbFilePath != null && !dbFilePath.isBlank()) {
            this.dbManager = new SqliteDatabaseManager(dbFilePath);
        }
    }

    public void attachDatabase(String dbFilePath) throws SQLException {
        this.dbManager = new SqliteDatabaseManager(dbFilePath);
        this.dbManager.initializeSchema();
    }

    public void initializeFromClasspathIfEmpty(String resourcePath) throws IOException, SQLException {
        if (dbManager != null) {
            dbManager.initializeSchema();
            if (dbManager.hasAnyData()) {
                loadFromDatabase();
                return;
            }
        }
        loadFromClasspath(resourcePath);
        persistToDatabase();
    }

    public void reinitializeFromClasspath(String resourcePath, boolean forceOverwrite) throws IOException, SQLException {
        if (!forceOverwrite && (!stations.isEmpty() || !trains.isEmpty() || (dbManager != null && dbManager.hasAnyData()))) {
            throw new IllegalStateException("Exista deja date active/persistate. Foloseste REINIT FORCE pentru suprascriere controlata.");
        }
        loadFromClasspath(resourcePath);
        persistToDatabase();
    }

    public void loadFromDatabase() throws SQLException {
        if (dbManager == null) {
            throw new IllegalStateException("Baza de date SQLite nu este configurata");
        }
        SqliteDatabaseManager.LoadedState state = dbManager.loadSnapshot();
        stations.clear();
        trains.clear();
        delayHistory.clear();
        stations.addAll(state.stations());
        trains.addAll(state.trains());
        delayHistory.addAll(state.history());
    }

    public void persistToDatabase() throws SQLException {
        if (dbManager == null) {
            return;
        }
        dbManager.saveSnapshot(stations, trains, delayHistory);
    }

    public void loadFromClasspath(String resourcePath) throws IOException {
        try (InputStream is = getClass().getClassLoader().getResourceAsStream(resourcePath)) {
            if (is == null) {
                throw new IOException("Nu am gasit resursa in classpath: " + resourcePath);
            }
            Dataset dataset = mapper.readValue(is, Dataset.class);
            validateDataset(dataset);
            applyDataset(dataset);
        }
    }

    public void loadFromFile(String filePath) throws IOException {
        Path path = Path.of(filePath);
        if (!Files.exists(path)) {
            throw new IOException("Fisierul nu exista: " + filePath);
        }
        Dataset dataset = mapper.readValue(path.toFile(), Dataset.class);
        validateDataset(dataset);
        applyDataset(dataset);
    }

    public void saveToFile(String filePath) throws IOException {
        Path path = Path.of(filePath);
        Path parent = path.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Dataset dataset = new Dataset();
        dataset.stations.addAll(stations);
        dataset.trains.addAll(trains);
        mapper.writeValue(new File(filePath), dataset);
        try {
            persistToDatabase();
        } catch (SQLException ex) {
            throw new IOException("Eroare la salvarea in baza de date SQLite: " + ex.getMessage(), ex);
        }
    }

    public void validateDataset(Dataset dataset) {
        if (dataset == null) {
            throw new IllegalArgumentException("Dataset JSON invalid (null)");
        }
        Set<String> stationCodes = new HashSet<>();
        if (dataset.stations != null) {
            for (Station s : dataset.stations) {
                if (s == null || s.getCode() == null || s.getCode().isBlank()) {
                    throw new IllegalArgumentException("Gara fara cod valid in JSON");
                }
                if (s.getName() == null || s.getName().isBlank()) {
                    throw new IllegalArgumentException("Gara " + s.getCode() + " nu are nume");
                }
                if (s.getPlatforms() <= 0) {
                    throw new IllegalArgumentException("Gara " + s.getCode() + " trebuie sa aiba cel putin o linie/peron");
                }
                String normalized = s.getCode().trim().toUpperCase();
                if (!stationCodes.add(normalized)) {
                    throw new IllegalArgumentException("Cod de gara duplicat in JSON: " + s.getCode());
                }
            }
        }

        Set<String> trainIds = new HashSet<>();
        if (dataset.trains != null) {
            for (Train t : dataset.trains) {
                if (t == null || t.getId() == null || t.getId().isBlank()) {
                    throw new IllegalArgumentException("Tren fara ID valid in JSON");
                }
                String normalizedId = t.getId().trim().toUpperCase();
                if (!trainIds.add(normalizedId)) {
                    throw new IllegalArgumentException("ID de tren duplicat in JSON: " + t.getId());
                }
                if (t.getDelayMinutes() < 0) {
                    throw new IllegalArgumentException("Intarziere initiala negativa pentru trenul " + t.getId());
                }

                List<TrainStop> route = t.getRoute() != null ? t.getRoute() : List.of();
                LocalTime prevTime = null;
                for (int i = 0; i < route.size(); i++) {
                    TrainStop stop = route.get(i);
                    if (stop.getStationCode() == null || !stationCodes.contains(stop.getStationCode().trim().toUpperCase())) {
                        throw new IllegalArgumentException("Statie inexistenta pe traseul trenului " + t.getId() + ": " + stop.getStationCode());
                    }
                    Station st = dataset.stations.stream()
                            .filter(s -> s.getCode().equalsIgnoreCase(stop.getStationCode().trim()))
                            .findFirst()
                            .orElseThrow();
                    if (stop.getPlatformAssigned() <= 0 || stop.getPlatformAssigned() > st.getPlatforms()) {
                        throw new IllegalArgumentException("Peron/linie invalid (" + stop.getPlatformAssigned() + ") in gara " + st.getCode() + " pentru trenul " + t.getId());
                    }

                    boolean isFirst = (i == 0);
                    boolean isLast = (i == route.size() - 1);

                    if (isFirst) {
                        if (stop.getDepartureTime() == null) {
                            throw new IllegalArgumentException("Prima oprire a trenului " + t.getId() + " trebuie sa aiba ora de plecare");
                        }
                        if (prevTime != null && stop.getDepartureTime().isBefore(prevTime)) {
                            throw new IllegalArgumentException("Succesiune invalida a orarelor la trenul " + t.getId());
                        }
                        prevTime = stop.getDepartureTime();
                    } else if (isLast) {
                        if (stop.getArrivalTime() == null) {
                            throw new IllegalArgumentException("Ultima oprire a trenului " + t.getId() + " trebuie sa aiba ora de sosire");
                        }
                        if (prevTime != null && stop.getArrivalTime().isBefore(prevTime)) {
                            throw new IllegalArgumentException("Sosirea in ultima gara este inaintea plecarii anterioare la trenul " + t.getId());
                        }
                        prevTime = stop.getArrivalTime();
                    } else {
                        if (stop.getArrivalTime() == null || stop.getDepartureTime() == null) {
                            throw new IllegalArgumentException("Oprirea intermediara " + stop.getStationCode() + " a trenului " + t.getId() + " necesita sosire si plecare");
                        }
                        if (stop.getDepartureTime().isBefore(stop.getArrivalTime())) {
                            throw new IllegalArgumentException("Plecare inainte de sosire la " + stop.getStationCode() + " pentru trenul " + t.getId());
                        }
                        if (prevTime != null && stop.getArrivalTime().isBefore(prevTime)) {
                            throw new IllegalArgumentException("Succesiune invalida a opririlor la trenul " + t.getId());
                        }
                        prevTime = stop.getDepartureTime();
                    }
                }
            }
        }
    }

    private void applyDataset(Dataset dataset) {
        stations.clear();
        trains.clear();
        delayHistory.clear();
        if (dataset != null) {
            if (dataset.stations != null) {
                stations.addAll(dataset.stations);
            }
            if (dataset.trains != null) {
                trains.addAll(dataset.trains);
            }
        }
    }

    public List<Station> getStations() {
        return Collections.unmodifiableList(stations);
    }

    public List<Train> getTrains() {
        return Collections.unmodifiableList(trains);
    }

    public List<DelayRecord> getDelayHistory() {
        return Collections.unmodifiableList(delayHistory);
    }

    public Optional<Station> findStationByCode(String code) {
        if (code == null) {
            return Optional.empty();
        }
        return stations.stream()
                .filter(s -> s.getCode().equalsIgnoreCase(code.trim()))
                .findFirst();
    }

    public Optional<Train> findTrainById(String id) {
        if (id == null) {
            return Optional.empty();
        }
        return trains.stream()
                .filter(t -> t.getId().equalsIgnoreCase(id.trim()))
                .findFirst();
    }

    // --- CRUD Stations ---

    public void addStation(Station station) {
        if (station == null) {
            throw new IllegalArgumentException("Statia nu poate fi nula");
        }
        if (findStationByCode(station.getCode()).isPresent()) {
            throw new IllegalArgumentException("Exista deja o statie cu codul: " + station.getCode());
        }
        if (station.getPlatforms() <= 0) {
            throw new IllegalArgumentException("Numarul de linii/peroane trebuie sa fie > 0");
        }
        stations.add(station);
    }

    public boolean updateStation(String code, String newName, int newPlatforms) {
        Optional<Station> existingOpt = findStationByCode(code);
        if (existingOpt.isEmpty() || newPlatforms <= 0) {
            return false;
        }
        Station updated = new Station(existingOpt.get().getCode(), newName, newPlatforms);
        stations.replaceAll(s -> s.getCode().equalsIgnoreCase(code.trim()) ? updated : s);
        return true;
    }

    public boolean deleteStation(String code) {
        if (code == null) {
            return false;
        }
        boolean usedInRoute = trains.stream()
                .flatMap(t -> t.getRoute().stream())
                .anyMatch(stop -> stop.getStationCode().equalsIgnoreCase(code.trim()));
        if (usedInRoute) {
            throw new IllegalStateException("Statia " + code + " este folosita in traseul unui tren existent");
        }
        return stations.removeIf(s -> s.getCode().equalsIgnoreCase(code.trim()));
    }

    // --- CRUD Trains ---

    public void addTrain(Train train) {
        if (train == null) {
            throw new IllegalArgumentException("Trenul nu poate fi nul");
        }
        if (findTrainById(train.getId()).isPresent()) {
            throw new IllegalArgumentException("Exista deja un tren cu ID-ul: " + train.getId());
        }
        trains.add(train);
    }

    public boolean updateTrain(String id, String newName, String newType, int delayMinutes) {
        Optional<Train> existingOpt = findTrainById(id);
        if (existingOpt.isEmpty() || delayMinutes < 0) {
            return false;
        }
        Train current = existingOpt.get();
        List<TrainStop> stopsCopy = new ArrayList<>(current.getRoute());
        Train updated = new Train(current.getId(), newName, newType, delayMinutes, stopsCopy);
        trains.replaceAll(t -> t.getId().equalsIgnoreCase(id.trim()) ? updated : t);
        return true;
    }

    public boolean deleteTrain(String id) {
        if (id == null) {
            return false;
        }
        return trains.removeIf(t -> t.getId().equalsIgnoreCase(id.trim()));
    }

    // --- Introducere si propagare intarzieri ---

    public List<String> applyDelayAtStation(
            String stationCode,
            String trainId,
            int additionalMinutes,
            String actorUsername,
            String note
    ) {
        if (additionalMinutes <= 0) {
            throw new IllegalArgumentException("Numarul de minute de intarziere trebuie sa fie pozitiv");
        }
        Station station = findStationByCode(stationCode)
                .orElseThrow(() -> new IllegalArgumentException("Gara nu a fost gasita: " + stationCode));
        Train train = findTrainById(trainId)
                .orElseThrow(() -> new IllegalArgumentException("Trenul nu a fost gasit: " + trainId));

        boolean stopExists = train.getRoute().stream()
                .anyMatch(s -> s.getStationCode().equalsIgnoreCase(station.getCode()));
        if (!stopExists) {
            throw new IllegalArgumentException("Gara " + station.getCode() + " nu apartine traseului trenului " + train.getId());
        }

        return propagateDelayAndCheckDayLimit(
                train.getId(),
                station.getCode(),
                additionalMinutes,
                true,
                actorUsername,
                note
        );
    }

    public List<String> propagateDelayAndCheckDayLimit(String trainId, int additionalMinutes, boolean clampToEndOfDay) {
        return propagateDelayAndCheckDayLimit(trainId, null, additionalMinutes, clampToEndOfDay, "system", null);
    }

    public List<String> propagateDelayAndCheckDayLimit(
            String trainId,
            String stationCode,
            int additionalMinutes,
            boolean clampToEndOfDay,
            String actorUsername,
            String note
    ) {
        List<String> warnings = new ArrayList<>();
        Train train = findTrainById(trainId)
                .orElseThrow(() -> new IllegalArgumentException("Trenul nu a fost gasit: " + trainId));

        train.addDelay(additionalMinutes);
        int totalDelay = train.getDelayMinutes();

        String resolvedNote = (note != null && !note.isBlank()) ? note.trim() : "Propagare intarziere";
        String resolvedActor = (actorUsername != null && !actorUsername.isBlank()) ? actorUsername.trim() : "system";
        delayHistory.add(new DelayRecord(
                train.getId(),
                stationCode,
                additionalMinutes,
                totalDelay,
                LocalDateTime.now(),
                resolvedActor,
                resolvedNote
        ));

        for (TrainStop stop : train.getRoute()) {
            LocalTime refArr = stop.getArrivalTime() != null ? stop.getArrivalTime() : stop.getDepartureTime();
            LocalTime refDep = stop.getDepartureTime() != null ? stop.getDepartureTime() : stop.getArrivalTime();

            var arr = scheduleCalculator.computeEffectiveTime(refArr, totalDelay, clampToEndOfDay);
            var dep = scheduleCalculator.computeEffectiveTime(refDep, totalDelay, clampToEndOfDay);

            if (arr.crossesMidnight() || dep.crossesMidnight()) {
                warnings.add("Limita zilei calendaristice (23:59) atinsa la trenul " + train.getId() +
                        " in statia " + stop.getStationCode() +
                        " (sosire efectiva: " + arr.effectiveTime() +
                        ", plecare efectiva: " + dep.effectiveTime() + ")");
            }
        }
        return warnings;
    }

    // --- Conflicte, capacitate si rezolvare prin intarziere suplimentara ---

    public List<String> detectPlatformConflicts() {
        List<String> conflicts = new ArrayList<>();
        for (int i = 0; i < trains.size(); i++) {
            for (int j = i + 1; j < trains.size(); j++) {
                Train t1 = trains.get(i);
                Train t2 = trains.get(j);
                for (TrainStop s1 : t1.getRoute()) {
                    for (TrainStop s2 : t2.getRoute()) {
                        boolean sameStationAndPlatform =
                                s1.getStationCode().equalsIgnoreCase(s2.getStationCode()) &&
                                        s1.getPlatformAssigned() == s2.getPlatformAssigned();

                        LocalTime arr1 = effectiveArrival(t1, s1);
                        LocalTime dep1 = effectiveDeparture(t1, s1);
                        LocalTime arr2 = effectiveArrival(t2, s2);
                        LocalTime dep2 = effectiveDeparture(t2, s2);

                        if (sameStationAndPlatform && intervalsOverlap(arr1, dep1, arr2, dep2)) {
                            conflicts.add("Conflict la statia " + s1.getStationCode() +
                                    ", peron/linie " + s1.getPlatformAssigned() +
                                    " intre " + t1.getId() + " (" + arr1 + "-" + dep1 + ")" +
                                    " si " + t2.getId() + " (" + arr2 + "-" + dep2 + ")");
                        }
                    }
                }
            }
        }
        return conflicts;
    }

    public List<String> detectStationCapacityViolations() {
        List<String> violations = new ArrayList<>();
        for (Station station : stations) {
            int maxPlatforms = station.getPlatforms();
            List<TrainStopInterval> intervals = new ArrayList<>();

            for (Train train : trains) {
                for (TrainStop stop : train.getRoute()) {
                    if (stop.getStationCode().equalsIgnoreCase(station.getCode())) {
                        intervals.add(new TrainStopInterval(
                                train.getId(),
                                effectiveArrival(train, stop),
                                effectiveDeparture(train, stop)
                        ));
                    }
                }
            }

            for (TrainStopInterval current : intervals) {
                long concurrent = intervals.stream()
                        .filter(other -> intervalsOverlap(current.arr(), current.dep(), other.arr(), other.dep()))
                        .count();
                if (concurrent > maxPlatforms) {
                    String msg = "Capacitate depasita in statia " + station.getCode() +
                            " (" + concurrent + " trenuri simultan, maxim " + maxPlatforms +
                            " linii) in intervalul " + current.arr() + "-" + current.dep();
                    if (!violations.contains(msg)) {
                        violations.add(msg);
                    }
                }
            }
        }
        return violations;
    }

    public List<String> resolveConflictsByDelayPropagation(String actorUsername) {
        List<String> actions = new ArrayList<>();
        int maxIterations = 25;

        for (int iter = 0; iter < maxIterations; iter++) {
            boolean adjustedInIteration = false;

            for (int i = 0; i < trains.size(); i++) {
                for (int j = i + 1; j < trains.size(); j++) {
                    Train t1 = trains.get(i);
                    Train t2 = trains.get(j);
                    for (TrainStop s1 : t1.getRoute()) {
                        for (TrainStop s2 : t2.getRoute()) {
                            if (!s1.getStationCode().equalsIgnoreCase(s2.getStationCode()) ||
                                    s1.getPlatformAssigned() != s2.getPlatformAssigned()) {
                                continue;
                            }

                            LocalTime arr1 = effectiveArrival(t1, s1);
                            LocalTime dep1 = effectiveDeparture(t1, s1);
                            LocalTime arr2 = effectiveArrival(t2, s2);
                            LocalTime dep2 = effectiveDeparture(t2, s2);

                            if (!intervalsOverlap(arr1, dep1, arr2, dep2)) {
                                continue;
                            }

                            Train lowerPriority = trainPriority(t1.getType()) >= trainPriority(t2.getType()) ? t2 : t1;
                            LocalTime blockerDep = (lowerPriority == t1) ? dep2 : dep1;
                            LocalTime affectedArr = (lowerPriority == t1) ? arr1 : arr2;

                            int deltaMinutes = 1;
                            if (!blockerDep.isBefore(affectedArr)) {
                                int diff = (blockerDep.toSecondOfDay() - affectedArr.toSecondOfDay()) / 60 + 1;
                                deltaMinutes = Math.max(1, diff);
                            }

                            propagateDelayAndCheckDayLimit(
                                    lowerPriority.getId(),
                                    s1.getStationCode(),
                                    deltaMinutes,
                                    true,
                                    actorUsername,
                                    "Intarziere suplimentara pentru eliberarea liniei " + s1.getPlatformAssigned()
                            );
                            actions.add("Trenul " + lowerPriority.getId() + " a primit +" + deltaMinutes +
                                    "m intarziere suplimentara in gara " + s1.getStationCode() +
                                    " si s-a propagat pe traseu");
                            adjustedInIteration = true;
                            break;
                        }
                        if (adjustedInIteration) {
                            break;
                        }
                    }
                    if (adjustedInIteration) {
                        break;
                    }
                }
                if (adjustedInIteration) {
                    break;
                }
            }

            if (!adjustedInIteration) {
                break;
            }
        }

        if (!detectPlatformConflicts().isEmpty()) {
            actions.add("Atentie: au ramas conflicte nerezolvate (posibil limita zilei 23:59 sau plafon de iteratii atins)");
        }
        return actions;
    }

    private int trainPriority(String type) {
        if (type == null) {
            return 1;
        }
        return switch (type.trim().toUpperCase()) {
            case "IC" -> 3;
            case "IR" -> 2;
            default -> 1;
        };
    }

    private LocalTime effectiveArrival(Train train, TrainStop stop) {
        LocalTime ref = stop.getArrivalTime() != null ? stop.getArrivalTime() : stop.getDepartureTime();
        return scheduleCalculator.computeEffectiveTime(ref, train.getDelayMinutes(), true).effectiveTime();
    }

    private LocalTime effectiveDeparture(Train train, TrainStop stop) {
        LocalTime ref = stop.getDepartureTime() != null ? stop.getDepartureTime() : stop.getArrivalTime();
        return scheduleCalculator.computeEffectiveTime(ref, train.getDelayMinutes(), true).effectiveTime();
    }

    private boolean intervalsOverlap(LocalTime aStart, LocalTime aEnd, LocalTime bStart, LocalTime bEnd) {
        return !aEnd.isBefore(bStart) && !bEnd.isBefore(aStart);
    }

    private record TrainStopInterval(String trainId, LocalTime arr, LocalTime dep) {}
}