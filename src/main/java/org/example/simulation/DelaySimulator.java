package org.example.simulation;
import org.example.model.*;import java.util.*;
public final class DelaySimulator {
 private DelaySimulator(){}
 public static void applyDelay(Train train,int stationId,int minutes){
  if(train==null||minutes<0)throw new IllegalArgumentException("Tren/ intarziere invalida");
  List<TrainStop> stops=train.getStops();int index=-1;
  for(int i=0;i<stops.size();i++)if(stops.get(i).getStation().getId()==stationId){index=i;break;}
  if(index<0)throw new IllegalArgumentException("Gara nu exista pe traseu");
  for(int i=index;i<stops.size();i++){
   TrainStop stop=stops.get(i);long next=(long)stop.getDelayMinutes()+minutes;
   if(next>Integer.MAX_VALUE)throw new IllegalArgumentException("Intarziere prea mare");
   if(stop.getPlannedArrival()!=null&&stop.getPlannedArrival().toSecondOfDay()+next*60>=86400)throw new IllegalArgumentException("Depaseste ziua calendaristica");
   if(stop.getPlannedDeparture()!=null&&stop.getPlannedDeparture().toSecondOfDay()+next*60>=86400)throw new IllegalArgumentException("Depaseste ziua calendaristica");
  }
  for(int i=index;i<stops.size();i++){TrainStop stop=stops.get(i);stop.setDelayMinutes(stop.getDelayMinutes()+minutes);}
 }
}
