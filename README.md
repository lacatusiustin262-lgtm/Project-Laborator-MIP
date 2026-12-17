# Sistem distribuit pentru simularea și monitorizarea traficului feroviar (Proiect MIP 2026–2027)

Aplicație client-server concurentă în Java, bazată pe comunicație prin socket-uri TCP (`ServerSocket` / `Socket`), cu persistență în bază de date relațională **SQLite** (populată inițial din JSON), gestionare a întârzierilor și conflictelor de ocupare a liniilor, autentificare pe roluri și generare de rapoarte statice în format **Markdown**.

---

## 1. Arhitectura aplicației

Proiectul este împărțit în două componente executabile distincte:

1. **Serverul (`org.example.Main` / `org.example.net.RailwayServer`)**
   - Gestionează starea comună a rețelei feroviare, regulile de simulare, concurența și persistența în SQLite (`data/railway.db`).
   - Acceptă conexiuni simultane de la mai mulți clienți folosind `ExecutorService` (`newCachedThreadPool`) și sincronizează operațiile critice asupra `RailwayRepository`.
   - Este singura componentă autorizată să modifice starea simulării și baza de date.

2. **Clientul (`org.example.net.RailwayClient`)**
   - Interfață exclusiv textuală (fără GUI).
   - Se conectează prin TCP la `localhost:5555`, trimite comenzi către server și afișează răspunsurile primite.
   - Folosește prompt dinamic:
     - `> ` înainte de autentificare;
     - `<utilizator>@CFR: ` după autentificare reușită (revine la `> ` după `LOGOUT`).

---

## 2. Tehnologii utilizate

- **Java 17** & **Maven**
- **TCP Sockets** (`java.net.ServerSocket`, `java.net.Socket`)
- **SQLite** via JDBC (`org.xerial:sqlite-jdbc`)
- **Jackson** (`jackson-databind`, `jackson-datatype-jsr310`) pentru import/export JSON
- **JUnit 5** (`org.junit.jupiter:junit-jupiter`) pentru testare unitară și de integrare

---

## 3. Cerințe preliminare și rulare

### Compilare și teste
```bash
mvn test
```

### Pornirea aplicației
1. **Pornește serverul:** rulează `org.example.Main`.
   - La prima pornire (când baza de date `data/railway.db` este goală), datele sunt importate automat din `src/main/resources/initial-data.json`, validate și salvate în SQLite.
   - La pornirile ulterioare, starea este încărcată direct din `data/railway.db` pentru a evita duplicarea datelor și pierderea modificărilor existente.
   - Serverul ascultă pe portul `5555`.
2. **Pornește unul sau mai mulți clienți:** rulează `org.example.net.RailwayClient` (separat, în timp ce `Main` rulează).

---

## 4. Conturi implicite și controlul accesului (RBAC)

Verificarea permisiunilor este realizată **exclusiv pe server**, pentru fiecare comandă protejată.

| Utilizator | Parolă | Rol | Permisiuni |
| --- | --- | --- | --- |
| `viewer` | `1234` | `VIEWER` | Consultare gări, trenuri, conflicte, capacitate, istoric întârzieri, generare rapoarte |
| `operator` | `1234` | `OPERATOR` | Permisiuni `VIEWER` + introducere întârzieri, adăugare gări/trenuri, salvare JSON/DB |
| `dispatcher` | `1234` | `DISPATCHER` | Toate permisiunile + ștergere gări/trenuri, rezolvare conflicte, reinițializare sistem (`REINIT`) |

---

## 5. Protocolul de aplicație (TCP, bazat pe linie)

- **Delimitarea mesajelor:** fiecare cerere și fiecare răspuns sunt transmise ca linii de text terminate prin `\n` (newline).
- **Structura cererii:** `COMANDA [param1] [param2] ...` (cuvinte cheie separate prin spații).
- **Structura răspunsului:**
  - `OK: ...` pentru operații executate cu succes;
  - `EROARE: ...` pentru comenzi invalide, parametri greșiți sau încălcări de validare;
  - `ACCES REFUZAT...` pentru operații nepermise rolului curent;
  - `ATENTIE: ...` / `CONFLICT: ...` / `CAPACITATE: ...` pentru avertismente de simulare;
  - liste multi-linie pentru interogări (`TRAINS`, `STATIONS`, `DELAY_HISTORY`, `CONFLICTS`).
- **Tratarea erorilor și deconectării:**
  - comenzile invalide sau excepțiile de validare/DB nu corup starea în memorie și nu închid serverul;
  - deconectarea bruscă a unui client sau comanda `EXIT` închide curat socket-ul sesiunii respective fără a afecta ceilalți clienți conectați.

---

## 6. Lista comenzilor suportate

| Comandă | Rol minim | Descriere |
| --- | --- | --- |
| `LOGIN <user> <parola>` | Neautentificat | Autentifică utilizatorul în sesiunea curentă |
| `LOGOUT` | Autentificat | Deloghează utilizatorul (promptul revine la `> `) |
| `WHOAMI` | Autentificat | Afișează utilizatorul și rolul curent |
| `TRAINS` | `VIEWER` | Listează trenurile, tipul și întârzierea curentă |
| `STATIONS` | `VIEWER` | Listează gările și numărul de linii disponibile |
| `DELAY <GARA> <TREN> <MIN> [motiv]` | `OPERATOR` | Introduce întârzierea în gara specificată, validează apartenența la traseu, propagă pe opririle următoare și salvează în SQLite |
| `DELAY_HISTORY` | `VIEWER` | Afișează istoricul întârzierilor aplicate |
| `CONFLICTS` | `VIEWER` | Detectează suprapunerile de ocupare a aceleiași linii pe ore efective |
| `CAPACITY` | `VIEWER` | Verifică dacă numărul de trenuri simultane depășește capacitatea gării |
| `RESOLVE_CONFLICTS` | `DISPATCHER` | Aplică întârzieri suplimentare deterministe pentru eliberarea liniilor |
| `ADD_STATION <COD> <LINII> <NUME>` | `OPERATOR` | Adaugă o gară nouă și persistă în SQLite |
| `DEL_STATION <COD>` | `DISPATCHER` | Șterge o gară (dacă nu este referită în traseul unui tren) |
| `ADD_TRAIN <ID> <TIP> <DELAY_MIN> <NUME>` | `OPERATOR` | Adaugă un tren nou și persistă în SQLite |
| `DEL_TRAIN <ID>` | `DISPATCHER` | Șterge un tren din rețea și persistă în SQLite |
| `REPORT [DAY\|WEEK] [cale_fisier]` | `VIEWER` | Generează raportul static Markdown pentru ziua curentă sau ultima săptămână |
| `SAVE [cale_fisier]` | `OPERATOR` | Salvează starea curentă în JSON și sincronizează cu SQLite |
| `REINIT [FORCE]` | `DISPATCHER` | Reinițializează sistemul din `initial-data.json` (fără `FORCE`, refuză suprascrierea datelor existente) |
| `EXIT` | Oricine | Închide conexiunea cu serverul |

---

## 7. Modelul de date și baza de date SQLite

Schema relațională din `data/railway.db` (cu `PRAGMA foreign_keys = ON`):

- **`stations`**: `code` (PK), `name`, `platforms` (`> 0`)
- **`trains`**: `id` (PK), `name`, `type`, `delay_minutes` (`>= 0`)
- **`train_stops`**: `id` (PK), `train_id` (FK -> `trains`), `stop_order`, `station_code` (FK -> `stations`), `arrival_time`, `departure_time`, `platform_assigned`, constrângere `UNIQUE(train_id, stop_order)`
- **`delay_history`**: `id` (PK), `train_id` (FK -> `trains`), `station_code`, `added_minutes`, `total_delay_after`, `recorded_at`, `actor_username`, `note`

### Reguli de validare la importul din JSON
- Codurile de gări și ID-urile de trenuri sunt unice.
- Toate opririle referă gări existente și linii în intervalul `1..platforms`.
- Pentru trasee: prima oprire are doar `departureTime`, ultima are doar `arrivalTime`, iar opririle intermediare au ambele.
- Orele sunt ordonate cronologic în intervalul zilei de circulație `00:00`–`23:59`.
- Comportament la reinițializare: comanda `REINIT` refuză suprascrierea accidentală dacă există deja date; suprascrierea controlată se face explicit cu `REINIT FORCE`.

---

## 8. Propagarea întârzierilor și rezolvarea conflictelor

- **Propagare:** o întârziere introdusă pentru un tren la o oprire se adaugă la întârzierea totală și se propagă pe traseu păstrând intervalele planificate.
- **Limita zilei (`23:59`):** `ScheduleCalculator` detectează depășirea miezului nopții și limitează ora efectivă la `23:59` emitând avertismente explicite.
- **Prioritizare și rezolvare conflicte:**
  - Prioritatea trenurilor este: `IC` (3) > `IR` (2) > `R` / `REGIO` (1).
  - La ocupare suprapusă pe aceeași linie în aceeași gară, trenul cu prioritate mai mică primește o întârziere suplimentară minimă suficientă pentru eliberarea liniei, propagată pe traseul său și înregistrată în `delay_history`.
  - Bucla de recalculare are un plafon maxim de iterații (`25`) pentru a preveni buclele infinite.

---

## 9. Rapoarte Markdown

Generate la cerere prin `REPORT [DAY|WEEK] [cale_fisier]`:
- Implicit: `reports/railway-report-day.md` (ziua curentă) sau `reports/railway-report-week.md` (ultima săptămână).
- Conținut:
  - indicatori sintetici (număr gări, număr trenuri, rată de punctualitate, întârziere medie, număr conflicte și depășiri de capacitate);
  - tabelul gărilor;
  - tabele per tren cu orar planificat vs. efectiv, linie asignată, întârziere și status limită zi (`23:59`);
  - istoricul întârzierilor pe intervalul selectat;
  - lista conflictelor de linie și a depășirilor de capacitate.