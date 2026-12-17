package org.example.service;

import org.example.model.DelayRecord;
import org.example.model.Station;
import org.example.model.Train;
import org.example.model.TrainStop;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

public class MarkdownReportGenerator {
    public enum ReportScope {
        DAY("Ziua curentă de circulație"),
        WEEK("Ultima săptămână de circulație");

        private final String label;

        ReportScope(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }
    }

    private final ScheduleCalculator scheduleCalculator = new ScheduleCalculator();

    public Path generateReport(RailwayRepository repository, String outputPath) throws IOException {
        return generateReport(repository, outputPath, ReportScope.DAY);
    }

    public Path generateReport(RailwayRepository repository, String outputPath, ReportScope scope) throws IOException {
        if (repository == null) {
            throw new IllegalArgumentException("Repository-ul nu poate fi nul");
        }
        ReportScope effectiveScope = scope != null ? scope : ReportScope.DAY;
        String defaultFile = (effectiveScope == ReportScope.WEEK)
                ? "reports/railway-report-week.md"
                : "reports/railway-report-day.md";
        String target = (outputPath == null || outputPath.isBlank()) ? defaultFile : outputPath.trim();

        Path path = Path.of(target);
        Path parent = path.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }

        List<Station> stations = repository.getStations();
        List<Train> trains = repository.getTrains();
        List<String> conflicts = repository.detectPlatformConflicts();
        List<String> capacityViolations = repository.detectStationCapacityViolations();
        List<DelayRecord> allHistory = repository.getDelayHistory();

        LocalDateTime cutoff = (effectiveScope == ReportScope.WEEK)
                ? LocalDateTime.now().minusDays(7)
                : LocalDateTime.now().toLocalDate().atStartOfDay();

        List<DelayRecord> filteredHistory = allHistory.stream()
                .filter(r -> r.getTimestamp() == null || !r.getTimestamp().isBefore(cutoff))
                .toList();

        long onTimeTrains = trains.stream().filter(t -> t.getDelayMinutes() == 0).count();
        double punctualityRate = trains.isEmpty() ? 100.0 : (onTimeTrains * 100.0) / trains.size();
        double avgDelay = trains.isEmpty()
                ? 0.0
                : trains.stream().mapToInt(Train::getDelayMinutes).average().orElse(0.0);

        DateTimeFormatter dtFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

        StringBuilder sb = new StringBuilder();
        sb.append("# Raport Sistem Trafic Feroviar — ").append(effectiveScope.getLabel()).append("\n\n");
        sb.append("Generat la: `").append(LocalDateTime.now().format(dtFmt)).append("`\n\n");

        sb.append("## 1. Indicatori sintetici de funcționare și punctualitate\n\n");
        sb.append("- **Perioada raportată:** ").append(effectiveScope.getLabel()).append("\n");
        sb.append("- **Număr gări:** ").append(stations.size()).append("\n");
        sb.append("- **Număr trenuri monitorizate:** ").append(trains.size()).append("\n");
        sb.append("- **Trenuri la timp (0 min întârziere):** ").append(onTimeTrains)
                .append(" (").append(String.format("%.1f%%", punctualityRate)).append(" punctualitate)\n");
        sb.append("- **Întârziere medie / tren:** ").append(String.format("%.1f min", avgDelay)).append("\n");
        sb.append("- **Conflicte de linie/peron:** ").append(conflicts.size()).append("\n");
        sb.append("- **Depășiri capacitate gări:** ").append(capacityViolations.size()).append("\n\n");

        sb.append("## 2. Gări\n\n");
        if (stations.isEmpty()) {
            sb.append("_Nu există gări înregistrate._\n\n");
        } else {
            sb.append("| Cod | Denumire | Linii disponibile |\n");
            sb.append("| --- | --- | ---: |\n");
            for (Station s : stations) {
                sb.append("| `").append(escapeMd(s.getCode())).append("` | ")
                        .append(escapeMd(s.getName())).append(" | ")
                        .append(s.getPlatforms()).append(" |\n");
            }
            sb.append("\n");
        }

        sb.append("## 3. Trenuri, trasee și orare (planificat vs. efectiv)\n\n");
        if (trains.isEmpty()) {
            sb.append("_Nu există trenuri înregistrate._\n\n");
        } else {
            for (Train t : trains) {
                int delay = t.getDelayMinutes();
                String statusBadge = delay == 0 ? "LA TIMP" : "ÎNTÂRZIAT +" + delay + "m";
                sb.append("### Tren `").append(escapeMd(t.getId())).append("` — ")
                        .append(escapeMd(t.getName() != null ? t.getName() : "(fără nume)"))
                        .append(" (`").append(statusBadge).append("`)\n\n");
                sb.append("- **Tip:** `").append(escapeMd(t.getType() != null ? t.getType() : "-")).append("`\n");
                sb.append("- **Întârziere cumulată / la destinație:** `").append(delay).append(" min`\n\n");

                List<TrainStop> route = t.getRoute();
                if (route.isEmpty()) {
                    sb.append("_Fără opriri definite pe rută._\n\n");
                } else {
                    sb.append("| # | Stație | Sosire plan. | Sosire ef. | Plecare plan. | Plecare ef. | Linie | Întârziere oprire | Limită zi |\n");
                    sb.append("| ---: | --- | --- | --- | --- | --- | ---: | ---: | --- |\n");
                    for (int i = 0; i < route.size(); i++) {
                        TrainStop stop = route.get(i);
                        String planArrStr = stop.getArrivalTime() != null ? stop.getArrivalTime().toString() : "-";
                        String planDepStr = stop.getDepartureTime() != null ? stop.getDepartureTime().toString() : "-";

                        LocalTime refArr = stop.getArrivalTime() != null ? stop.getArrivalTime() : stop.getDepartureTime();
                        LocalTime refDep = stop.getDepartureTime() != null ? stop.getDepartureTime() : stop.getArrivalTime();

                        var arr = scheduleCalculator.computeEffectiveTime(refArr, delay, true);
                        var dep = scheduleCalculator.computeEffectiveTime(refDep, delay, true);

                        String effArrStr = stop.getArrivalTime() != null ? arr.effectiveTime().toString() : "-";
                        String effDepStr = stop.getDepartureTime() != null ? dep.effectiveTime().toString() : "-";
                        String dayStatus = (arr.crossesMidnight() || dep.crossesMidnight()) ? "Depășește 23:59" : "OK";

                        sb.append("| ").append(i + 1).append(" | `").append(escapeMd(stop.getStationCode())).append("` | ")
                                .append(planArrStr).append(" | ").append(effArrStr).append(" | ")
                                .append(planDepStr).append(" | ").append(effDepStr).append(" | ")
                                .append(stop.getPlatformAssigned()).append(" | +").append(delay).append("m | ")
                                .append(dayStatus).append(" |\n");
                    }
                    sb.append("\n");
                }
            }
        }

        sb.append("## 4. Istoricul întârzierilor (").append(effectiveScope.getLabel()).append(")\n\n");
        if (filteredHistory.isEmpty()) {
            sb.append("_Nu există întârzieri înregistrate în intervalul selectat._\n\n");
        } else {
            sb.append("| Moment | Tren | Gară | Adăugat | Total după | Utilizator | Observații |\n");
            sb.append("| --- | --- | --- | ---: | ---: | --- | --- |\n");
            for (DelayRecord r : filteredHistory) {
                String ts = r.getTimestamp() != null ? r.getTimestamp().format(dtFmt) : "-";
                String st = r.getStationCode() != null ? r.getStationCode() : "-";
                sb.append("| `").append(escapeMd(ts)).append("` | ")
                        .append("`").append(escapeMd(r.getTrainId())).append("` | ")
                        .append("`").append(escapeMd(st)).append("` | ")
                        .append("+").append(r.getAddedMinutes()).append("m | ")
                        .append(r.getTotalDelayAfter()).append("m | ")
                        .append("`").append(escapeMd(r.getActorUsername())).append("` | ")
                        .append(escapeMd(r.getNote())).append(" |\n");
            }
            sb.append("\n");
        }

        sb.append("## 5. Conflicte de linie și capacitate gări\n\n");
        if (conflicts.isEmpty() && capacityViolations.isEmpty()) {
            sb.append("Nu au fost detectate conflicte de linie sau depășiri de capacitate.\n");
        } else {
            for (String conflict : conflicts) {
                sb.append("- **Conflict linie:** ").append(escapeMd(conflict)).append("\n");
            }
            for (String violation : capacityViolations) {
                sb.append("- **Capacitate gară:** ").append(escapeMd(violation)).append("\n");
            }
        }

        Files.writeString(path, sb.toString(), StandardCharsets.UTF_8);
        return path;
    }

    private String escapeMd(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("|", "\\|").replace("\n", " ");
    }
}