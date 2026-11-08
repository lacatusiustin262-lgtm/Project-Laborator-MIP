package org.example.reports;






import org.example.model.*;import org.example.database.*;import java.io.*;import java.nio.charset.StandardCharsets;import java.nio.file.*;import java.sql.*;import java.time.*;import java.time.format.DateTimeFormatter;import java.util.*;

public class ReportGenerator {
 public Path generate(String type)throws SQLException,IOException{
  
  if(!type.equals("DAILY")&&!type.equals("WEEKLY"))throw new IllegalArgumentException("Tip raport invalid");

  Path dir=Path.of("reports-output");
  Files.createDirectories(dir);

  
  Path file=dir.resolve(type.toLowerCase()+"-"+LocalDate.now()+".md");

  StringBuilder b=new StringBuilder("# Raport "+type+" - "+LocalDate.now()+"\n\n");

  if (type.equals("DAILY")) {
    b.append("Stare curenta a simularii (snapshot zilnic).\n\n");
    appendTrainSchedules(b);
    b.append("\n## Conflicte rezolvate (jurnal - astazi)\n\n");
    appendConflictLog(b, LocalDate.now().atStartOfDay(), LocalDate.now().plusDays(1).atStartOfDay());
  } else {
    
    LocalDate end = LocalDate.now();
    LocalDate start = end.minusDays(6);
    b.append("Agregat pe ").append(start).append(" - ").append(end).append(" (7 zile).\n\n");
    appendTrainSchedules(b);
    b.append("\n## Conflicte rezolvate (ultimele 7 zile)\n\n");
    appendConflictLog(b, start.atStartOfDay(), end.plusDays(1).atStartOfDay());
    b.append("\n## Statistici saptamanale\n\n");
    appendWeeklyStats(b, start, end);
  }

  
  Files.writeString(file,b.toString(),StandardCharsets.UTF_8);
  return file.toAbsolutePath();
 }

 private void appendTrainSchedules(StringBuilder b) throws SQLException {
  
  for(Train t:new TrainRepository().findAll()){
   b.append("## ").append(t.getId()).append("\n\n| Gara | Sosire | Plecare | Intarziere (min) |\n|---|---|---|---:|\n");
   for(TrainStop s:t.getStops())b.append("| ").append(s.getStation().getName()).append(" | ").append(s.getEffectiveArrival()).append(" | ").append(s.getEffectiveDeparture()).append(" | ").append(s.getDelayMinutes()).append(" |\n");
  }
 }

 private void appendConflictLog(StringBuilder b, LocalDateTime from, LocalDateTime to) throws SQLException {
  String sql = "SELECT created_at,station_id,train_id,delay_added,details FROM conflict_log WHERE created_at >= ? AND created_at < ? ORDER BY created_at";
  try(Connection c=DatabaseManager.getConnection();PreparedStatement p=c.prepareStatement(sql)){
   p.setString(1, from.toString());
   p.setString(2, to.toString());
   try(ResultSet r=p.executeQuery()){
    boolean any = false;
    while(r.next()){
     any = true;
     b.append("- ").append(r.getString(1)).append(" gara ").append(r.getInt(2)).append(" tren ").append(r.getString(3)).append(" +").append(r.getInt(4)).append(" min (").append(r.getString(5)).append(")\n");
    }
    if(!any)b.append("*(niciun conflict in perioada selectata)*\n");
   }
  }
 }

 private void appendWeeklyStats(StringBuilder b, LocalDate start, LocalDate end) throws SQLException {
  
  String sql = """
    SELECT DATE(created_at) as day, COUNT(*) as cnt, SUM(delay_added) as total_delay
    FROM conflict_log
    WHERE DATE(created_at) BETWEEN ? AND ?
    GROUP BY DATE(created_at)
    ORDER BY day
    """;
  try(Connection c=DatabaseManager.getConnection();PreparedStatement p=c.prepareStatement(sql)){
   p.setString(1, start.toString());
   p.setString(2, end.toString());
   try(ResultSet r=p.executeQuery()){
    b.append("| Zi | Conflicte | Intarziere totala (min) |\n|---|---:|---:|\n");
    while(r.next()){
     b.append("| ").append(r.getString(1)).append(" | ").append(r.getInt(2)).append(" | ").append(r.getInt(3)).append(" |\n");
    }
   }
  }

  
  String sql2 = """
    SELECT train_id, COUNT(*) as cnt, SUM(delay_added) as total_delay
    FROM conflict_log
    WHERE DATE(created_at) BETWEEN ? AND ?
    GROUP BY train_id
    ORDER BY total_delay DESC
    LIMIT 5
    """;
  try(Connection c=DatabaseManager.getConnection();PreparedStatement p=c.prepareStatement(sql2)){
   p.setString(1, start.toString());
   p.setString(2, end.toString());
   try(ResultSet r=p.executeQuery()){
    b.append("\n### Top 5 trenuri cu cele mai multe intarzieri generate de conflicte\n\n");
    b.append("| Tren | Evenimente | Intarziere totala (min) |\n|---|---:|---:|\n");
    while(r.next()){
     b.append("| ").append(r.getString(1)).append(" | ").append(r.getInt(2)).append(" | ").append(r.getInt(3)).append(" |\n");
    }
   }
  }
 }
}
