package at.jku.ce.scheduler.logic;

import at.jku.ce.scheduler.data.CsvImporter;
import at.jku.ce.scheduler.data.ProfileGenerator;
import at.jku.ce.scheduler.model.DayData;
import at.jku.ce.scheduler.model.Device;
import at.jku.ce.scheduler.model.HourlyProfile;
import at.jku.ce.scheduler.wot.ThingClient;

import java.time.LocalDate;
import java.util.List;
import java.util.NavigableMap;

/**
 * Einziger Einstiegspunkt der Oberfläche in die Logik (Trennung Präsentation / Logik).
 * Plant mit beiden Algorithmen, vergleicht die Kosten und startet das Gerät über die WoT-Schnittstelle.
 */
public class PlanningService {

    /** Ergebnis für die Anzeige. fixed* ist null, wenn keine feste Startzeit angegeben wurde (UC2). */
    public record Plan(Device device, LocalDate date, HourlyProfile profile,
                       int start1, EnergySimulator.Result result1,
                       int start2, EnergySimulator.Result result2,
                       Integer fixedStart, EnergySimulator.Result fixedResult,
                       String thingStatus) {

        /** Einsparung von Algorithmus 2 gegenüber Algorithmus 1 in €. */
        public double savingEur() {
            return result1.costEur() - result2.costEur();
        }
    }

    private final NavigableMap<LocalDate, DayData> days;
    private final List<Device> devices;
    private final ThingClient things;
    private final EnergySimulator simulator = new EnergySimulator();
    private final Scheduler algo1 = new PriceOnlyScheduler();
    private final Scheduler algo2 = new PvBatteryScheduler(simulator);

    public PlanningService(List<Device> devices, ThingClient things) {
        this(CsvImporter.loadDefault(), devices, things);
    }

    public PlanningService(NavigableMap<LocalDate, DayData> days, List<Device> devices, ThingClient things) {
        if (days.isEmpty()) {
            throw new IllegalArgumentException("Keine Tagesdaten vorhanden");
        }
        this.days = days;
        this.devices = devices;
        this.things = things;
    }

    public List<Device> devices() {
        return devices;
    }

    public LocalDate firstDate() {
        return days.firstKey();
    }

    public LocalDate lastDate() {
        return days.lastKey();
    }

    public boolean hasData(LocalDate date) {
        return days.containsKey(date);
    }

    public Plan plan(Device device, LocalDate date, int finishByHour, Integer fixedStart) {
        DayData day = days.get(date);
        if (day == null) {
            throw new IllegalArgumentException("Keine Daten für " + date);
        }
        HourlyProfile profile = ProfileGenerator.generate(day);

        int s1 = algo1.planStartHour(device, profile, finishByHour);
        int s2 = algo2.planStartHour(device, profile, finishByHour);
        EnergySimulator.Result fixed = null;
        if (fixedStart != null) {
            if (fixedStart < 0 || fixedStart > Scheduler.lastStart(device, 24)) {
                throw new IllegalArgumentException("Feste Startzeit " + fixedStart + ":00 passt nicht in den Tag");
            }
            fixed = simulator.simulate(profile, device, fixedStart);
        }

        // Empfohlenen Plan (Algorithmus 2) über die WoT-Action "start" an das Gerät schicken
        String status = null;
        if (things != null) {
            things.start(device.id(), s2);
            status = things.status(device.id());
        }
        return new Plan(device, date, profile,
                s1, simulator.simulate(profile, device, s1),
                s2, simulator.simulate(profile, device, s2),
                fixedStart, fixed, status);
    }
}
