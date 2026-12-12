package at.jku.ce.scheduler.logic;

import at.jku.ce.scheduler.model.Device;
import at.jku.ce.scheduler.model.HourlyProfile;

/**
 * Gemeinsames Interface der beiden Algorithmen (Strategy-Pattern, siehe MS 1).
 * Algorithmus 1: PriceOnlyScheduler, Algorithmus 2: PvBatteryScheduler.
 */
public interface Scheduler {

    String name();

    /**
     * @param earliestHour frühestens Start ab (Stunde 0-23)
     * @param finishByHour spätestens fertig bis (Stunde 1-24)
     * @return Startstunde 0-23 des günstigsten Fensters innerhalb von earliestHour und finishByHour
     */
    int planStartHour(Device device, HourlyProfile profile, int earliestHour, int finishByHour);

    /** Ohne untere Grenze: Start ab 0 Uhr erlaubt. */
    default int planStartHour(Device device, HourlyProfile profile, int finishByHour) {
        return planStartHour(device, profile, 0, finishByHour);
    }

    /** Letzte mögliche Startstunde; wirft, wenn das Gerät nicht mehr rechtzeitig fertig wird. */
    static int lastStart(Device device, int finishByHour) {
        int last = finishByHour - (int) Math.ceil(device.durationH());
        if (last < 0 || finishByHour > 24) {
            throw new IllegalArgumentException(device.name() + " wird bis " + finishByHour + ":00 nicht fertig");
        }
        return last;
    }

    /** Wie lastStart, prüft zusätzlich, dass im Fenster [earliestHour, finishByHour] überhaupt ein Start passt. */
    static int lastStart(Device device, int earliestHour, int finishByHour) {
        if (earliestHour < 0 || earliestHour > 23) {
            throw new IllegalArgumentException("Frühestens ab muss zwischen 0 und 23 Uhr liegen");
        }
        int last = lastStart(device, finishByHour);
        if (last < earliestHour) {
            throw new IllegalArgumentException(String.format("Zwischen %02d:00 und %02d:00 Uhr passt %s nicht hinein "
                    + "(Dauer %s h). Wähle ein größeres Zeitfenster.", earliestHour, finishByHour, device.name(), device.durationH()));
        }
        return last;
    }
}
