# Proiect MIP — Simulare și monitorizare feroviara

Aplicatie client-server TCP pe `127.0.0.1:5000` cu protocol JSON.

## Cerinte

- JDK 21+
- Maven

## Rulare

Din radacina proiectului:

```bash
mvn clean test
```

Pornire server:

```bash
export RAILWAY_ADMIN_PASSWORD='parola-admin-lunga'
export RAILWAY_OPERATOR_PASSWORD='parola-operator-lunga'
mvn exec:java -Dexec.mainClass=org.example.server.RailwayServer
```

Pornire client (in alt terminal):

```bash
mvn exec:java -Dexec.mainClass=org.example.client.RailwayClient
```

## Autentificare

La prima pornire se creeaza conturile:

- `admin` — rol ADMIN
- `operator` — rol OPERATOR

Parolele sunt luate din variabilele de mediu `RAILWAY_ADMIN_PASSWORD` si `RAILWAY_OPERATOR_PASSWORD` (minim 8 caractere).

## Comenzi in client

```
LOGIN admin <parola>
HELP
PING
STATIONS
TRAINS
TRAIN <id>
DELAY <idTren> <idGara> <minute>
RESOLVE
REPORT DAILY
REPORT WEEKLY
ADD_STATION <id> <nume> <nrLinii>
DELETE_STATION <id>
DELETE_TRAIN <id>
EXIT
```

Pentru `ADD_TRAIN` si `ADD_USER` trimite JSON pe o singura linie:

```json
{"op":"ADD_USER","username":"nou","password":"parola-lunga","role":"OPERATOR"}
```

```json
{"op":"ADD_TRAIN","id":"R100","stations":[{"stationId":1,"departure":"12:00"},{"stationId":2,"arrival":"13:00","departure":"13:10"},{"stationId":3,"arrival":"14:00"}]}
```

## Roluri

- **ADMIN**: CRUD gări, trenuri, utilizatori
- **OPERATOR**: consultare, întârzieri, rezolvare conflicte, rapoarte

## Baza de date

Fișierul `railway.db` (SQLite) se creează automat în directorul de lucru. Datele inițiale din `initial-data.json` se importă doar dacă baza este goală.

## Rapoarte

`REPORT DAILY` și `REPORT WEEKLY` generează fișiere Markdown în `reports-output/`.

## Teste

Proiectul include 21 de teste automate:

- `SimulationTest` — propagare întârzieră, rezolvare conflict, validare traseu
- `EdgeCaseTest` — limite de zi (23:59), validări de traseu, obiecte nule
- `ConflictTest` — detectare conflict, rezolvare deterministă
- `ConcurrencyTest` — determinism și acces concurent

Rulare:

```bash
mvn clean test
```
