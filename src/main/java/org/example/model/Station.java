package org.example.model;

public class Station {
    private String code;
    private String name;
    private int platforms;

    public Station() {
    }

    public Station(String code, String name, int platforms) {
        if (code == null || code.isBlank()) {
            throw new IllegalArgumentException("Codul statiei este obligatoriu");
        }
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Numele statiei este obligatoriu");
        }
        if (platforms <= 0) {
            throw new IllegalArgumentException("Numarul de peroane trebuie sa fie > 0");
        }
        this.code = code;
        this.name = name;
        this.platforms = platforms;
    }

    public boolean isStationFull(int occupiedPlatforms) {
        return occupiedPlatforms >= platforms;
    }

    public String getCode() {
        return code;
    }

    public String getName() {
        return name;
    }

    public int getPlatforms() {
        return platforms;
    }
}