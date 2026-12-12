package at.jku.ce.scheduler.logic;

import at.jku.ce.scheduler.model.Device;

/** Algorithmus 1: günstigstes zusammenhängendes Fenster nur nach Netzstrompreis (Sliding Window). */
public class PriceOnlyScheduler implements Scheduler {

    @Override
    public int planStartHour(Device device, double[] prices, int finishByHour) {
        int hours = (int) Math.ceil(device.durationH());
        int lastStart = finishByHour - hours;
        if (prices.length != 24 || hours < 1 || lastStart < 0) {
            throw new IllegalArgumentException("Kein gültiges Zeitfenster für " + device.name());
        }
        int bestStart = 0;
        double bestCost = Double.MAX_VALUE;
        for (int start = 0; start <= lastStart; start++) {
            double cost = 0;
            for (int h = start; h < start + hours; h++) {
                cost += prices[h];
            }
            if (cost < bestCost) {
                bestCost = cost;
                bestStart = start;
            }
        }
        return bestStart;
    }
}
