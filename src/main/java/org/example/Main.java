package org.example;

import org.example.database.DatabaseManager;
import org.example.database.StationRepository;
import org.example.database.TrainRepository;
import org.example.model.Station;
import org.example.model.Train;
import org.example.model.TrainStop;
import org.example.simulation.DelaySimulator;
import org.example.simulation.TrainValidator;

import java.sql.SQLException;
import java.time.LocalTime;

public class Main {

    public static void main(String[] args) {

        try {
            
            DatabaseManager.initializeDatabase();
            System.out.println("Baza de date a fost initializata!");

            
            Station brasov = new Station(1, "Brasov", 5);
            Station ploiesti = new Station(2, "Ploiesti", 4);
            Station bucuresti = new Station(3, "Bucuresti", 8);

            StationRepository stationRepository = new StationRepository();

            stationRepository.save(brasov);
            stationRepository.save(ploiesti);
            stationRepository.save(bucuresti);

            System.out.println("Garile disponibile:");

            for (Station station : stationRepository.findAll()) {
                System.out.println(
                        station.getId() + " - "
                                + station.getName() + " - "
                                + station.getPlatformCount() + " linii"
                );
            }

            
            TrainRepository trainRepository = new TrainRepository();

            Train train = trainRepository.findById("IR1632");

            
            if (train == null) {
                train = new Train("IR1632");

                train.addStop(new TrainStop(
                        brasov,
                        null,
                        LocalTime.of(8, 0)
                ));

                train.addStop(new TrainStop(
                        ploiesti,
                        LocalTime.of(9, 30),
                        LocalTime.of(9, 40)
                ));

                train.addStop(new TrainStop(
                        bucuresti,
                        LocalTime.of(10, 30),
                        null
                ));

                TrainValidator.validate(train);
                trainRepository.save(train);

                System.out.println("Trenul a fost creat si salvat!");
            } else {
                System.out.println("Trenul exista deja in SQLite.");
                TrainValidator.validate(train);
            }

            
            System.out.println("\nSituatia inainte de simulare:");
            afiseazaTren(train);

            
            boolean faraIntarzieri = true;

            for (TrainStop stop : train.getStops()) {
                if (stop.getDelayMinutes() != 0) {
                    faraIntarzieri = false;
                    break;
                }
            }

            if (faraIntarzieri) {
                DelaySimulator.applyDelay(train, 2, 15);
                trainRepository.updateDelays(train);

                System.out.println(
                        "\nIntarzierea de 15 minute a fost salvata!"
                );
            } else {
                System.out.println(
                        "\nExista deja intarzieri salvate. "
                                + "Nu aplicam din nou intarzierea de test."
                );
            }

            
            Train verifiedTrain = trainRepository.findById("IR1632");

            if (verifiedTrain == null) {
                throw new IllegalStateException("Trenul nu a putut fi recuperat.");
            }

            System.out.println("\nSituatia citita din SQLite:");
            afiseazaTren(verifiedTrain);

        } catch (SQLException | IllegalArgumentException | IllegalStateException e) {
            System.err.println("Eroare: " + e.getMessage());
        }
    }

    
    private static void afiseazaTren(Train train) {

        System.out.println("Tren: " + train.getId());

        for (TrainStop stop : train.getStops()) {
            System.out.println(
                    "Gara: " + stop.getStation().getName()
                            + " | Sosire: " + stop.getEffectiveArrival()
                            + " | Plecare: " + stop.getEffectiveDeparture()
                            + " | Intarziere: "
                            + stop.getDelayMinutes() + " minute"
            );
        }
    }
}

