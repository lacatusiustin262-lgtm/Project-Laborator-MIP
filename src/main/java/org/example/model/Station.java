package org.example.model;

public class Station {

    private final int id;
    private String name;
    private int platformCount;

    public Station(int id, String name, int platformCount) {
        if (id <= 0) {
            throw new IllegalArgumentException("ID invalid");
        }

        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Nume invalid");
        }

        if (platformCount <= 0) {
            throw new IllegalArgumentException("Numar de linii invalid");
        }

        this.id = id;
        this.name = name;
        this.platformCount = platformCount;
    }

    public int getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public int getPlatformCount() {
        return platformCount;
    }
}
