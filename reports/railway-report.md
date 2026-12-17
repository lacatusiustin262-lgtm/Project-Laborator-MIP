# Raport Sistem Trafic Feroviar

Generat la: `2026-12-15 17:44:58`

## 1. Rezumat

- **Număr gări:** 2
- **Număr trenuri:** 2
- **Înregistrări în istoricul întârzierilor:** 1
- **Conflicte detectate pe peroane:** 1

## 2. Gări

| Cod | Denumire | Număr peroane |
| --- | --- | ---: |
| `BUC_NORD` | Bucuresti Nord | 2 |
| `BV_CENT` | Brasov Central | 3 |

## 3. Trenuri și rute (planificat vs. efectiv)

### Tren `IR-1581` — Tren InterRegio 1581

- **Tip:** `IR`
- **Întârziere curentă:** `10 min`

| Stație | Sosire planificată | Sosire efectivă | Plecare planificată | Plecare efectivă | Peron | Limită zi |
| --- | --- | --- | --- | --- | ---: | --- |
| `BUC_NORD` | 08:10 | 08:20 | 08:25 | 08:35 | 1 | OK |
| `BV_CENT` | 10:40 | 10:50 | 10:50 | 11:00 | 1 | OK |

### Tren `R-3001` — Tren Regio 3001

- **Tip:** `REGIO`
- **Întârziere curentă:** `10 min`

| Stație | Sosire planificată | Sosire efectivă | Plecare planificată | Plecare efectivă | Peron | Limită zi |
| --- | --- | --- | --- | --- | ---: | --- |
| `BUC_NORD` | 08:05 | 08:15 | 08:20 | 08:30 | 1 | OK |

## 4. Istoricul întârzierilor

| Moment | Tren | Adăugat | Total după | Utilizator | Observații |
| --- | --- | ---: | ---: | --- | --- |
| `2026-12-15 17:44:16` | `IR-1581` | +10m | 10m | `operator` | Test_intarziere |

## 5. Conflicte de peron

- Conflict la statia BUC_NORD, peron 1 intre IR-1581 (08:20-08:35) si R-3001 (08:15-08:30)
