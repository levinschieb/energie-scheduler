package at.jku.ce.scheduler.logic;

import at.jku.ce.scheduler.model.Device;

/**
 * Gemeinsames Interface der beiden Algorithmen (Strategy-Pattern, siehe MS 1).
 * Algorithmus 1: PriceOnlyScheduler. Algorithmus 2 (PV + Batterie) kommt in eine eigene Klasse.
 */
public interface Scheduler {

    /**
     * @param device       einzuplanendes Gerät
     * @param pricesCtKwh  24 Stundenpreise in ct/kWh
     * @param finishByHour spätestens fertig bis (Stunde 1-24)
     * @return Startstunde 0-23 des günstigsten Fensters
     */
    int planStartHour(Device device, double[] pricesCtKwh, int finishByHour);
}
