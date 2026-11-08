package org.example;
import org.example.model.*;import org.example.simulation.*;import org.junit.jupiter.api.Test;import java.time.*;import java.util.*;import static org.junit.jupiter.api.Assertions.*;
class SimulationTest {
 private Train train(String id){Station a=new Station(1,"A",1),b=new Station(2,"B",1),c=new Station(3,"C",1);Train t=new Train(id);t.addStop(new TrainStop(a,null,LocalTime.of(8,0)));t.addStop(new TrainStop(b,LocalTime.of(9,0),LocalTime.of(9,10)));t.addStop(new TrainStop(c,LocalTime.of(10,0),null));return t;}
 @Test void delayPropagates(){Train t=train("T1");DelaySimulator.applyDelay(t,2,15);assertEquals(LocalTime.of(9,15),t.getStops().get(1).getEffectiveArrival());assertEquals(LocalTime.of(10,15),t.getStops().get(2).getEffectiveArrival());}
 @Test void negativeDelayRejected(){assertThrows(IllegalArgumentException.class,()->DelaySimulator.applyDelay(train("T1"),2,-1));}
 @Test void conflictResolved(){Train a=train("A"),b=train("B");var events=ConflictEngine.resolve(List.of(a,b));assertFalse(events.isEmpty());assertEquals(10,b.getStops().get(1).getDelayMinutes());}
 @Test void validSchedule(){assertDoesNotThrow(()->TrainValidator.validate(train("T1")));}
}
