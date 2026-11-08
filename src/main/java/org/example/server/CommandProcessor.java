package org.example.server;
import com.fasterxml.jackson.databind.JsonNode;import com.fasterxml.jackson.databind.node.ObjectNode;
import org.example.protocol.Protocol;import org.example.database.*;import org.example.model.*;import org.example.security.AuthService;import org.example.simulation.*;import org.example.reports.ReportGenerator;
import java.sql.*;import java.time.*;import java.util.*;
public class CommandProcessor {
 private final AuthService auth=new AuthService();private final StationRepository stations=new StationRepository();private final TrainRepository trains=new TrainRepository();private final SimulationService simulation=new SimulationService();
 private AuthService.Role role=null;private String user=null;
 public ObjectNode process(JsonNode req){
  try{
   String op=req.path("op").asText("").toUpperCase(Locale.ROOT);
   if(op.equals("LOGIN")){
    role=auth.authenticate(req.path("username").asText(),req.path("password").asText());user=role==null?null:req.path("username").asText();return Protocol.response(role!=null,role==null?"Date de autentificare incorecte":"Autentificat ca "+user+" ("+role+")");
   }
   if(role==null)return Protocol.response(false,"Autentificare necesara: LOGIN");
   switch(op){
    case "PING":return Protocol.response(true,"PONG");
    case "HELP":return Protocol.response(true,"STATIONS, TRAIN, TRAINS, ADD_STATION, DELETE_STATION, ADD_TRAIN, EDIT_TRAIN, DELETE_TRAIN, DELAY, RESOLVE, REPORT, ADD_USER, EXIT");
    case "STATIONS":{StringJoiner j=new StringJoiner("; ");for(Station st:stations.findAll())j.add(st.getId()+" "+st.getName()+" ("+st.getPlatformCount()+" linii)");return Protocol.response(true,j.toString());}
    case "TRAINS":{StringJoiner j=new StringJoiner("; ");for(Train t:trains.findAll())j.add(t.getId());return Protocol.response(true,j.toString());}
    case "TRAIN":{Train t=trains.findById(req.path("id").asText());if(t==null)return Protocol.response(false,"Tren inexistent");StringJoiner j=new StringJoiner("; ",t.getId()+": ","");for(TrainStop s:t.getStops())j.add(s.getStation().getName()+" ["+s.getEffectiveArrival()+" - "+s.getEffectiveDeparture()+"] +"+s.getDelayMinutes()+" min");return Protocol.response(true,j.toString());}
    case "DELAY":{return Protocol.response(true,simulation.addDelay(req.path("id").asText(),req.path("stationId").asInt(),req.path("minutes").asInt(-1)));}
    case "RESOLVE":return Protocol.response(true,simulation.resolve());
    case "REPORT":return Protocol.response(true,"Raport generat: "+new ReportGenerator().generate(req.path("type").asText("DAILY").toUpperCase()));
    case "ADD_STATION":{admin();stations.save(new Station(req.path("id").asInt(),req.path("name").asText(),req.path("platformCount").asInt()));return Protocol.response(true,"Gara salvata");}
    case "DELETE_STATION":{admin();return Protocol.response(true,stations.delete(req.path("id").asInt())?"Gara stearsa":"Gara inexistenta");}
    case "DELETE_TRAIN":{admin();return Protocol.response(true,trains.delete(req.path("id").asText())?"Tren sters":"Tren inexistent");}
    case "ADD_TRAIN":{
     admin();Train t=new Train(req.path("id").asText());JsonNode stops=req.path("stops");if(!stops.isArray())throw new IllegalArgumentException("stops trebuie sa fie lista");
     for(JsonNode n:stops){Station s=stations.findById(n.path("stationId").asInt());if(s==null)throw new IllegalArgumentException("Gara inexistenta");String a=n.path("arrival").asText("");String d=n.path("departure").asText("");t.addStop(new TrainStop(s,a.isBlank()?null:LocalTime.parse(a),d.isBlank()?null:LocalTime.parse(d)));}
     TrainValidator.validate(t);if(trains.findById(t.getId())!=null)throw new IllegalArgumentException("Tren existent: foloseste alt ID");trains.save(t);return Protocol.response(true,"Tren salvat");
    }
    case "EDIT_TRAIN":{
     admin();String trainId=req.path("id").asText();Train t=trains.findById(trainId);if(t==null)return Protocol.response(false,"Tren inexistent");
     JsonNode stops=req.path("stops");if(!stops.isArray())throw new IllegalArgumentException("stops trebuie sa fie lista");
     t.clearStops();
     for(JsonNode n:stops){
      Station s=stations.findById(n.path("stationId").asInt());if(s==null)throw new IllegalArgumentException("Gara inexistenta: "+n.path("stationId").asInt());
      String a=n.path("arrival").asText("");String d=n.path("departure").asText("");
      t.addStop(new TrainStop(s,a.isBlank()?null:LocalTime.parse(a),d.isBlank()?null:LocalTime.parse(d)));
     }
     TrainValidator.validate(t);trains.save(t);return Protocol.response(true,"Traseu tren actualizat");
    }
    case "ADD_USER":{admin();auth.create(req.path("username").asText(),req.path("password").asText(),AuthService.Role.valueOf(req.path("role").asText()));return Protocol.response(true,"Utilizator creat");}
    default:return Protocol.response(false,"Comanda necunoscuta");
   }
  }catch(Exception e){return Protocol.response(false,e.getClass().getSimpleName()+": "+e.getMessage());}
 }
 private void admin(){if(role!=AuthService.Role.ADMIN)throw new SecurityException("Operatie permisa doar administratorului");}
}
