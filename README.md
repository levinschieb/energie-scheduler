# Smarter Energie-Scheduler

KT Communications Engineering (JKU, WS 2026), Gruppe 7.

Java-Anwendung, die zeitlich verschiebbare Haushaltsgeräte (E-Auto, Boiler, Trockner, Waschmaschine)
zu günstigen Strompreisen bzw. bei PV-Überschuss einplant. Die Geräte werden als simulierte
Web-of-Things-"Things" über HTTP angesprochen.

## Voraussetzungen

- JDK 17 oder neuer
- Maven 3.9+

## Befehle

```bash
mvn test                 # Tests (WoT-Server + Scheduler)
mvn compile exec:java    # Konsolen-Demo: Server starten, Geräte planen
mvn javafx:run           # JavaFX-Oberfläche (aktuell nur Platzhalter)
```

## Aufbau

```
at.jku.ce.scheduler
├── model/   Device, DeviceState
├── logic/   Scheduler (Interface), PriceOnlyScheduler (Algorithmus 1)
├── wot/     ThingServer, ThingClient, SimulatedThing
├── ui/      MainApp (JavaFX)
└── Demo     Konsolen-Demo
```

Noch offen (laut MS 1): `data/` (CsvImporter, ProfileGenerator), Algorithmus 2 (PV + Batterie),
EnergySimulator, CostCalculator, InputView/ResultView/MainController.

## WoT-Schnittstelle

Server läuft nur auf localhost (Port 8080 in der Demo), ohne Authentifizierung.

| Methode | Pfad | Bedeutung |
|---|---|---|
| GET | `/things` | Liste aller Things |
| GET | `/things/{id}` | Thing Description (JSON, Vorlage in `resources/things/thing-template.json`) |
| GET | `/things/{id}/properties/status` | `{"status":"IDLE"}` oder `RUNNING` |
| GET | `/things/{id}/properties/power` | Nennleistung in kW |
| POST | `/things/{id}/actions/start` | Body `{"startHour":15}` |
| POST | `/things/{id}/actions/stop` | Gerät stoppen |

IDs: `e-auto`, `boiler`, `trockner`, `waschmaschine`.

## KI-Hinweis

Das Grundgerüst wurde mit Unterstützung von Claude (Anthropic) erstellt. Der Code wird vom Team
geprüft, getestet und angepasst.
