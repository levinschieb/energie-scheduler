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
     * @param finishByHour spätestens fertig bis (Stunde 1-24)
     * @return Startstunde 0-23 des günstigsten Fensters
     */
    int planStartHour(Device device, HourlyProfile profile, int finishByHour);

    /** Letzte mögliche Startstunde; wirft, wenn das Gerät nicht mehr rechtzeitig fertig wird. */
    static int lastStart(Device device, int finishByHour) {
        int last = finishByHour - (int) Math.ceil(device.durationH());
        if (last < 0 || finishByHour > 24) {
            throw new IllegalArgumentException(device.name() + " wird bis " + finishByHour + ":00 nicht fertig");
        }
        return last;
    }
}
